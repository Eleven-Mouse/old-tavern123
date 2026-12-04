# 本地开发：Docker 依赖 + 本机前后端

适用于 Windows + Docker Desktop（Linux 容器）。MySQL、Redis 在 Docker 中运行，Java 后端和各前端在本机运行。配置仅用于本地开发，不用于正式营业部署。

## 1. 启动 MySQL 和 Redis

在仓库根目录执行：

```powershell
docker compose config --quiet
docker compose up -d --wait --wait-timeout 300
docker compose ps
```

如提示找不到 `docker`，先安装/启动 Docker Desktop，并重新打开终端。Docker Desktop 已安装但未加入 PATH 时，可使用 `& 'C:\Program Files\Docker\Docker\resources\bin\docker.exe'` 替代命令中的 `docker`。

| 服务 | 本机连接地址 | 连接信息 |
| --- | --- | --- |
| MySQL | `127.0.0.1:3306` | 数据库 `drink-open`，用户 `root`，本地开发密码 `123456` |
| Redis | `127.0.0.1:6379` | 数据库 `0`，无密码 |
| 后端 | `http://localhost:48081` | Spring profile 为 `local` |
| 后台前端 | `http://localhost:80` | 使用下面的 `pnpm dev-server` 命令 |

这些连接信息与现有 `yshop-drink-boot3/yshop-server/src/main/resources/application-local.yaml` 一致，无需改后端数据源。容器端口仅绑定本机回环地址；现有本机 MySQL/Redis 若占用同一端口，需要先停止对应服务。若选择改 Compose 左侧宿主机端口，须同步修改后端 local 配置中的主、从数据源 URL 或 Redis 端口。

首次启动会向新建数据卷导入完整初始化 SQL（已包含员工下单权限菜单）；后续启动保留数据，不重复导入，也不自动升级已有库。管理员仍需按岗位授权。初始化脚本包含基础配置和演示数据，不能直接作为营业数据使用。

如果自行创建了 MySQL 容器，未使用根目录 Compose，请在 Navicat / DataGrip 中执行以下语句，再选中 `drink-open`，使用“运行 SQL 文件”导入 [完整初始化 SQL](yshop-drink-boot3/sql/yixiang-drink-open-full.sql)。只需导入这一个文件，不再执行员工权限补丁或其他历史增量。

```sql
CREATE DATABASE `drink-open`
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

该 SQL 仅适用于空库，执行报错立即停止，不可用它覆盖或升级已有业务库。导入完成后执行以下语句核对基础表数量，当前整理版应返回 `138`：

```sql
SELECT COUNT(*) AS table_count
FROM information_schema.tables
WHERE table_schema = 'drink-open' AND table_type = 'BASE TABLE';
```

## 2. 在本机启动后端

使用 JDK 17、Maven 3.8+。在 IDEA 打开 `yshop-drink-boot3`，运行 `yshop-server` 模块中的 `co.yixiang.yshop.server.YshopServerApplication`，设置 Active profiles 为 `local`。

也可先在仓库根目录打包，再运行：

```powershell
Set-Location .\yshop-drink-boot3
mvn -pl yshop-server -am package -DskipTests
java -jar .\yshop-server\target\yshop-server.jar --spring.profiles.active=local
```

`-DskipTests` 仅用于本地打包启动，不代表完成测试验收。数据库和缓存就绪后，可访问 `http://localhost:48081/actuator/health` 检查后端健康状态。微信、短信等外部渠道仍需配置自己的有效参数，本配置不代表这些渠道已联调。

现有 local 配置的 `yshop.file-path` 是其他开发机的路径。在 IDEA 环境变量中设置 `YSHOP_FILE_PATH=D:/Project/yshop-drink/data/file/`，或在上述 Java 命令后追加 `--yshop.file-path=D:/Project/yshop-drink/data/file/`，用于本机文件上传。

## 3. 在本机启动后台前端

另开终端，从仓库根目录执行：

```powershell
Set-Location .\yshop-drink-vue3
pnpm install --frozen-lockfile
pnpm dev-server
```

此命令显式加载现有 `.env.dev`，API 指向 `http://localhost:48081/admin-api`，上传指向本机后端。若本机 80 端口被占用，可执行 `pnpm dev-server --port 5173`，并按终端显示地址访问。

顾客端、服务员端继续使用各自开发工具本地启动；真机联调时应使用电脑局域网 IP 访问后端，手机上的 `localhost` 指向手机自身。MySQL 和 Redis 保持仅本机访问即可。

## 4. 检查与停止

以下命令回到仓库根目录执行：

```powershell
docker compose exec mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -u root -D "$MYSQL_DATABASE" -e "SHOW TABLES;"'
docker compose exec redis redis-cli ping
docker compose logs --tail 80 mysql redis
docker compose stop
```

Redis 正常返回 `PONG`；MySQL 应能列出业务表。若初始化报错，先查看日志，排除原因后使用另一个 Compose 项目名创建全新数据卷重试，例如 `docker compose -p old-tavern-local-retry up -d --wait --wait-timeout 300`；先停止旧容器以释放端口，保留失败数据卷供检查，勿在半初始化数据库上重复导入完整 SQL。

`docker compose stop` 和 `docker compose down` 都保留命名数据卷。不要执行 `docker compose down -v`，该参数会删除数据库与缓存数据。默认项目名为 `old-tavern-local`，不复用仓库旧版全容器部署的卷。
