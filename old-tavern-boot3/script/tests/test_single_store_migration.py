"""仅在独立临时 MySQL 8 实例运行：校验 datadir 后创建并清理专用测试库。"""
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
                                text=True, encoding='utf-8', capture_output=True)
        if succeeds:
            assert result.returncode == 0, result.stderr
        return result

    actual = sql('SELECT @@datadir;').stdout.strip()
    assert Path(actual).resolve() == Path(args.datadir).resolve(), '实例 datadir 不匹配，拒绝创建测试库'
    migration = (Path(__file__).resolve().parents[2] / 'sql/20261023-remove-tenancy.sql').read_text(encoding='utf-8')
    fixture = '''
CREATE TABLE system_tenant(id bigint PRIMARY KEY);
CREATE TABLE system_tenant_package(id bigint PRIMARY KEY);
CREATE TABLE system_role(id bigint PRIMARY KEY, code varchar(64), name varchar(64), tenant_id bigint);
CREATE TABLE system_menu(id bigint PRIMARY KEY, parent_id bigint, name varchar(64), path varchar(64), component varchar(100), permission varchar(100));
CREATE TABLE system_role_menu(id bigint PRIMARY KEY, role_id bigint, menu_id bigint, tenant_id bigint);
CREATE TABLE infra_codegen_table(id bigint PRIMARY KEY, table_name varchar(100));
CREATE TABLE infra_codegen_column(id bigint PRIMARY KEY, table_id bigint, column_name varchar(100));
CREATE TABLE business_orders(id bigint PRIMARY KEY, order_no varchar(64), status int, tenant_id bigint NULL,
 UNIQUE KEY uk_order(tenant_id,order_no), KEY idx_status(tenant_id,status DESC), KEY idx_tenant(tenant_id));
INSERT INTO system_role VALUES(1,'tenant_admin','租户管理员',0);
INSERT INTO system_menu VALUES(1,0,'系统管理','system',NULL,''),(2,1,'租户管理','tenant',NULL,''),
 (3,2,'租户列表','list','system/tenant/index',''),(4,3,'新增','','','system:tenant:create'),
 (5,1,'用户管理','user','system/user/index','system:user:query');
INSERT INTO system_role_menu VALUES(1,1,4,0),(2,1,5,0);
INSERT INTO infra_codegen_table VALUES(1,'business_orders'),(2,'system_tenant');
INSERT INTO infra_codegen_column VALUES(1,1,'tenant_id'),(2,1,'order_no'),(3,2,'id');
INSERT INTO business_orders VALUES(1,'A',10,0),(2,NULL,10,0),(3,NULL,20,0);
'''
    cases = {
        'success': '',
        'multiple_tenants': "INSERT INTO business_orders VALUES(4,'B',10,9);",
        'unique_conflict': "INSERT INTO business_orders VALUES(4,'A',10,NULL);",
        'role_conflict': "INSERT INTO system_role VALUES(2,'store_admin','已有角色',0);",
    }
    for case, extra in cases.items():
        database = 'old_tavern_migration_test_' + uuid.uuid4().hex[:12]
        try:
            sql(f'CREATE DATABASE `{database}` CHARACTER SET utf8mb4;')
            sql(fixture + extra, database)
            result = sql(migration, database, succeeds=case == 'success')
            if case == 'success':
                assert sql("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND column_name='tenant_id';", database).stdout.strip() == '0'
                assert sql('SELECT COUNT(*) FROM business_orders;', database).stdout.strip() == '3'
                assert sql('SELECT GROUP_CONCAT(id ORDER BY id) FROM system_menu;', database).stdout.strip() == '1,5'
                assert sql('SELECT menu_id FROM system_role_menu;', database).stdout.strip() == '5'
                assert sql('SELECT code FROM system_role;', database).stdout.strip() == 'store_admin'
                assert sql('SELECT column_name FROM infra_codegen_column;', database).stdout.strip() == 'order_no'
                assert sql("SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='business_orders' AND index_name='uk_order';", database).stdout.strip() == 'order_no'
                assert sql("SELECT collation FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='business_orders' AND index_name='idx_status';", database).stdout.strip() == 'D'
                assert sql("SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='business_orders' AND index_name='idx_tenant';", database).stdout.strip() == '0'
                sql(migration, database)
                assert sql('SELECT COUNT(*) FROM business_orders;', database).stdout.strip() == '3'
            else:
                assert result.returncode != 0, f'{case} 应阻止迁移'
                expected = {'multiple_tenants': '存在多个租户', 'unique_conflict': '唯一键冲突', 'role_conflict': '角色编码已占用'}[case]
                assert expected in result.stderr, result.stderr
                assert sql("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='business_orders' AND column_name='tenant_id';", database).stdout.strip() == '1'
                assert sql('SELECT COUNT(*) FROM system_menu;', database).stdout.strip() == '5'
            print(f'{case}: PASS')
        finally:
            sql(f'DROP DATABASE IF EXISTS `{database}`;')

    database = 'old_tavern_migration_test_' + uuid.uuid4().hex[:12]
    try:
        sql(f'CREATE DATABASE `{database}` CHARACTER SET utf8mb4;')
        base = Path(__file__).resolve().parents[2] / 'sql'
        sql((base / 'yixiang-drink-open-full.sql').read_text(encoding='utf-8'), database)
        sql((base / 'system-social-client.sql').read_text(encoding='utf-8'), database)
        assert sql("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND column_name='tenant_id';", database).stdout.strip() == '0'
        assert sql("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('system_tenant','system_tenant_package');", database).stdout.strip() == '0'
        assert sql("SELECT COUNT(*) FROM system_menu WHERE path='tenant' OR permission LIKE 'system:tenant%';", database).stdout.strip() == '0'
        print('full_initialization: PASS')
    finally:
        sql(f'DROP DATABASE IF EXISTS `{database}`;')


if __name__ == '__main__':
    main()
