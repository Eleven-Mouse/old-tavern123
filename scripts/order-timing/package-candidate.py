"""整理独立测试候选包，不替换 upload、不连接服务器。"""
from pathlib import Path
import hashlib
import json
import shutil

root = Path(__file__).resolve().parents[2]
state = json.loads((root / 'tmp-order-timing-release-state.json').read_text(encoding='utf-8-sig'))
candidate = Path(state['root']).resolve()
if candidate.parent != root or not candidate.name.startswith(('tmp-order-timing-release-', 'tmp-performance-release-')):
    raise SystemExit('候选绝对路径不符')
source = root / 'yshop-drink-boot3'
backend = candidate / 'backend'
if backend.exists():
    raise SystemExit('后端候选目录已存在，拒绝混入旧文件')
backend.mkdir()
excluded = {'target', 'node_modules', 'src/test', '__pycache__'}
for module in source.glob('yshop-*'):
    if not module.is_dir():
        continue
    for file in module.rglob('*'):
        if not file.is_file():
            continue
        relative = file.relative_to(source)
        if any(part.startswith('.') or part in excluded for part in relative.parts) or 'src/test/' in relative.as_posix():
            continue
        if file.suffix.lower() in {'.pem', '.key', '.jks', '.p12', '.pfx', '.log', '.iml'}:
            continue
        if file.name.startswith('application') and file.suffix in {'.yaml', '.yml', '.properties'}:
            continue
        target = backend / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(file, target)
for name in ('pom.xml', 'lombok.config'):
    shutil.copy2(source / name, backend / name)
shutil.copy2(source / 'Dockerfile.cloudbase', backend / 'Dockerfile')
shutil.copy2(source / 'Dockerfile.cloudbase.dockerignore', backend / '.dockerignore')
for name in ('application.yaml', 'logback.xml', 'entrypoint.sh', 'maven-settings.xml'):
    target = backend / 'script/cloudbase' / name
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes((source / 'script/cloudbase' / name).read_bytes().replace(b'\r\n', b'\n'))

records = []
for scope in ('backend', 'admin', 'staff', 'customer-h5', 'mp-weixin'):
    directory = candidate / scope
    if not directory.is_dir() or not any(directory.iterdir()):
        raise SystemExit(f'缺少本轮构建：{scope}')
    if scope not in ('backend', 'mp-weixin') and not (directory / 'index.html').is_file():
        raise SystemExit(f'缺少入口：{scope}')
    for file in sorted(directory.rglob('*')):
        if file.is_file():
            records.append({'path': file.relative_to(candidate).as_posix(), 'size': file.stat().st_size,
                            'sha256': hashlib.sha256(file.read_bytes()).hexdigest()})
(candidate / 'release-files.json').write_text(json.dumps(records, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
for record in records:
    file = candidate / record['path']
    assert file.stat().st_size == record['size'] and hashlib.sha256(file.read_bytes()).hexdigest() == record['sha256']
shutil.copy2(root / 'tmp-order-timing-git-status.txt', candidate / 'git-status.txt')
text = f'''# 点单耗时采样测试候选包

Git 基线：{state['gitHead']}。包含当前工作区未提交改动，见 git-status.txt；不是隔离单一提交的发布。
目标：根目录 AGENTS.md 已确认的 CloudBase 测试环境。独立候选目录，尚未替换 upload、上传或部署。

- backend/：筛选后的源码构建上下文，Dockerfile 路径为 Dockerfile，受控环境变量继续由云端注入；不含本地 JAR、开发配置、凭据或测试源码。
- admin/：/admin/ 与 Hash 路由；包含出品屏，默认不开启点单采样。
- staff/：/staff/，production H5。
- customer-h5/：现有 /h5/ 基础路径，供自动浏览器采样。不是微信小程序真机验收。
- mp-weixin/：固定测试后端的小程序编译产物。需要微信工具预览/上传，不作为静态目录上传。
- release-files.json：上述目录逐文件 SHA-256，已重新读取核验。交付说明、清单、git-status.txt 不作为业务内容上传。

验证详情见仓库 docs/改造方案/点单链路耗时采样与自动测试-20261122.md 和本轮 tmp-order-timing-*.log。
已知限制：后台全量 234/239，5 项营业时间用例失败；顾客全量 137/140，3 项消费记录用例失败。
服务员 101 项通过；后端定向 30 项通过；诊断/自动采样边界 5 项通过。不能称全量通过或批准正式营业。
实际各端构建退出结果、浏览器资源核验及最终类型检查需以交付时新增的 validation.json 为准。

本轮无需新增 SQL。当前工作区其他业务改动的历史迁移仍须核实，不能因为本轮无 SQL 就认为可直接部署。
待具备专用测试桌台、商品及合法测试账号后，再核对在线版本、完成部署并由脚本自动采样。
自动采样保留测试订单和库存影响，未获得后续处理授权前不自动制作、收款、清台或删除历史。
'''
(candidate / 'README-候选包.md').write_text(text, encoding='utf-8')
print(json.dumps({'candidate': str(candidate), 'files': len(records), 'sha256': 'verified', 'deployed': False}, ensure_ascii=False))
