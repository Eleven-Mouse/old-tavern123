"""在校验过 datadir 的独立 MySQL 8 实例运行微信身份迁移回归。"""
import argparse
from pathlib import Path
import subprocess
import uuid


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--mysql', required=True)
    parser.add_argument('--port', required=True, type=int)
    parser.add_argument('--datadir', required=True)
    args = parser.parse_args()
    command = [args.mysql, '--no-defaults', '--protocol=TCP', '--host=127.0.0.1',
               f'--port={args.port}', '--user=root', '--default-character-set=utf8mb4', '--raw', '-N', '-B']

    def sql(source, database=None, succeeds=True):
        result = subprocess.run(command + ([database] if database else []), input=source,
                                text=True, encoding='utf-8', capture_output=True, timeout=60)
        if succeeds:
            assert result.returncode == 0, result.stderr
        return result

    actual = sql('SELECT @@datadir;').stdout.strip()
    assert Path(actual).resolve() == Path(args.datadir).resolve(), 'datadir 不匹配，拒绝操作'
    assert Path(actual).resolve().is_relative_to(Path(__file__).resolve().parents[3] / 'output'), '仅允许 output 下独立实例'
    migration = (Path(__file__).resolve().parents[2] / 'sql/20261023-wechat-login-identity.sql').read_text(encoding='utf-8')
    fixture = '''CREATE TABLE yshop_user (id bigint PRIMARY KEY AUTO_INCREMENT,
    routine_openid varchar(100) DEFAULT NULL, deleted bit DEFAULT b'0');'''
    for case in ['success', 'duplicate', 'wrong_index']:
        database = 'wechat_identity_test_' + uuid.uuid4().hex[:12]
        try:
            sql(f'CREATE DATABASE `{database}` CHARACTER SET utf8mb4;')
            sql(fixture, database)
            if case == 'duplicate':
                sql("INSERT INTO yshop_user(routine_openid) VALUES(' same '),('same');", database)
                result = sql(migration, database, succeeds=False)
                assert result.returncode != 0 and 'Duplicate WeChat identities' in result.stderr, result.stderr
                assert sql('SELECT routine_openid FROM yshop_user WHERE id=1;', database).stdout.strip() == 'same'
                assert sql('SELECT LENGTH(routine_openid) FROM yshop_user WHERE id=1;', database).stdout.strip() == '6'
            elif case == 'wrong_index':
                sql('CREATE INDEX uk_user_routine_openid ON yshop_user(routine_openid);', database)
                result = sql(migration, database, succeeds=False)
                assert result.returncode != 0 and 'Unexpected uk_user_routine_openid' in result.stderr, result.stderr
            else:
                sql("INSERT INTO yshop_user(routine_openid) VALUES(NULL),(''),(' '),('  WxIdentity  ');", database)
                sql(migration, database)
                sql(migration, database)
                assert sql('SELECT COUNT(*) FROM yshop_user WHERE routine_openid IS NULL;', database).stdout.strip() == '3'
                assert sql("SELECT routine_openid FROM yshop_user WHERE id=4;", database).stdout.strip() == 'WxIdentity'
                sql("INSERT INTO yshop_user(routine_openid) VALUES('wxidentity'),(NULL);", database)
                assert sql("SELECT id FROM yshop_user WHERE routine_openid='WxIdentity';", database).stdout.strip() == '4'
                sql("UPDATE yshop_user SET deleted=b'1' WHERE id=4;", database)
                rejected = sql("INSERT INTO yshop_user(routine_openid) VALUES('WxIdentity');", database, succeeds=False)
                assert rejected.returncode != 0, '逻辑删除身份不得被新账号占用'
            print(case + ': PASS')
        finally:
            sql(f'DROP DATABASE IF EXISTS `{database}`;')

    database = 'wechat_identity_test_' + uuid.uuid4().hex[:12]
    try:
        sql(f'CREATE DATABASE `{database}` CHARACTER SET utf8mb4;')
        base = Path(__file__).resolve().parents[2] / 'sql'
        sql((base / 'yixiang-drink-open-full.sql').read_text(encoding='utf-8'), database)
        sql(migration, database)
        assert sql("SELECT collation_name FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='yshop_user' AND column_name='routine_openid';", database).stdout.strip() == 'utf8mb4_bin'
        print('full_initialization: PASS')
    finally:
        sql(f'DROP DATABASE IF EXISTS `{database}`;')


if __name__ == '__main__':
    main()
