# CloudBase 国内站部署候选配置

日期：2026-10-28。状态：供审阅、构建及独立测试环境验证，尚未部署，不代表准许正式营业。

## 目标与方案

保留 Java 17 / Spring Boot 3 模块化单体、MySQL 8、Redis 和现有 REST 接口。首发仍为堂食、员工出品、整桌账单和商户码线下收款；新线上支付、自动平台验券、外卖/自取不在本次部署范围。保留隐私提示、自愿手机号登录、微信一键登录和人工点单，订单至少保存 3 年。

默认方案：容器承载后端，独立 MySQL 和 Redis 经内网连接，商品图使用现有 COS/S3 文件适配。代价是分别核实资源费用、网络、权限和备份。备选是先用常驻云主机承载现有单体，保留相同数据库与存储；若云托管无法提供可靠后台 CPU 和长连接运行条件，应采用该方案，不为迁云重写业务。

**关键待确认项：** [CloudBase 服务开发说明](https://docs.cloudbase.net/run/develop/developing-guide)要求无状态，并提示请求完成后的后台 CPU 可能不可用。项目已有 Redis 消息消费、异步短信、定时任务和 WebSocket，不能仅设置最小实例数就断言后台可用。须确认具体服务形态、CPU 分配和计费模式，并在独立环境完成空闲期间消息消费、任务及长连接验证；不满足即停止发布。

## 本轮资源检查证据

通过已授权 CLI 对指定环境只读检查；环境 ID 不写入此通用模板。

| 检查 | 返回结果 | 能证明的范围 |
|---|---|---|
| 环境详情 | 上海地域，个人版，NORMAL | 环境存在；不能证明容器、数据库及其他产品额度均包含 |
| cloudrun list | Total=0 | 未列出服务；云托管是否开通、是否具备可靠后台 CPU 尚未确认 |
| db instance list | TotalCount=0 | 此环境 CloudBase MySQL 列表为空；未盘点账号全部 CDB 实例 |
| 环境资源详情 | 有自带数据库记录、无 PostgreSQL 记录 | 自带数据库不能视为现有 MySQL 的替代品 |
| storage rules get | 所有人可读，创建者及管理员可写 | 仅为 CloudBase 存储规则；不代表 COS IAM、应用文件读取和预签名链路均已验收 |
| 环境存储详情 | 存储桶正常、静态托管 online，无自定义存储域名 | 不代表商品图上传、商户码或敏感文件权限已验收 |

这些是 2026-10-28 的检查结果，部署前应重新查询，不读取订单、会员、配置表中的业务数据或密钥。

## 文件与使用边界

- `Dockerfile.cloudbase`：从后端完整 Maven 多模块源码构建；构建与运行使用 Java 17，运行进程为非 root 用户。不会使用本地 target 中的旧 JAR。
- `Dockerfile.cloudbase.dockerignore`：仅用于本 Dockerfile 的上传白名单，排除 SQL、开发配置、测试资源、target、环境文件与常见证书文件。
- `maven-settings.xml`：仅在云端构建通过 `mvn -s` 加载，将 central 的依赖和插件下载映射到阿里云 HTTPS 公共代理，保留项目其他仓库。Dockerfile 使用 Maven 原生 HTTP 下载重试上限 5 次，429/503 退避及 Retry-After 按解析器默认策略处理，不修改本机全局 Maven 设置、不关闭证书校验。见[阿里云镜像说明](https://developer.aliyun.com/mirror/maven)与[Maven Resolver 配置](https://maven.apache.org/resolver-archives/resolver-1.9.24/configuration.html)。
- `script/cloudbase/application.yaml`：独立云端配置。构建时在镜像构建目录中替换原 application.yaml，运行时显式指定该文件，不改宿主机原配置。这样既保留本地开发方式，也不把旧 YAML 中的第三方凭据和上游地址带入云端 JAR。
- `entrypoint.sh`：要求显式 prod、必填参数、HTTPS 和有效端口；拒绝额外启动参数；通过 exec 将信号交给 JVM。禁止模拟身份、演示模式和新线上支付。
- `logback.xml`：仅输出标准日志，由平台采集，不依赖容器本地日志归档。
- `environment.env.example`：无凭据变量清单。实际值只放受控配置或被忽略的 environment.env，不发到聊天、不提交。
- `script/tests/test_cloudbase_deployment.py`：离线检查 YAML、XML 及启动门禁，假的 JVM 不会访问外部服务。

不要从仓库根目录上传四个工程，也不要直接上传 tmp 中此前的构建草稿。必须以本后端目录为构建上下文，并使用支持 Dockerfile 专用 ignore 文件的 Docker/BuildKit；[Docker 官方规则](https://docs.docker.com/build/concepts/context/#dockerignore-files)规定专用 ignore 文件优先于根 ignore。若平台上传器不遵守该规则，先在本机审核构建产物，再仅上传镜像，不上传未经筛选的源码压缩包。白名单不能替代发布前源码凭据扫描。

## 配置项

| 变量 | 填写要求 |
|---|---|
| SPRING_PROFILES_ACTIVE | 必须为 prod，不允许混用 local/dev |
| PORT | 云托管注入；服务默认配置 48081，实际监听跟随 PORT |
| MYSQL_JDBC_URL | 独立 MySQL 的完整 JDBC URL；核对库名、时区、字符集及 TLS。优先 VERIFY_IDENTITY 并提供可信证书，不在 URL 中携带账号密码 |
| MYSQL_DATABASE | 同一连接串中的数据库名，供元数据配置使用，不能填另一个库 |
| MYSQL_USERNAME / MYSQL_PASSWORD | 独立应用账号，限制到目标库；迁移使用单独受控账号，不使用 root |
| REDIS_HOST / REDIS_PORT / REDIS_DATABASE | 内网实例地址及逻辑库，不使用 localhost；默认端口 6379、库 0。TLS 端口以实例为准 |
| REDIS_USERNAME / REDIS_PASSWORD / REDIS_SSL_ENABLED | 用户名按实例要求可空；密码必填。TLS 默认 false 不代表已确认可以明文传输；发布前按网络和实例要求设置并验证 Redisson 和 Spring Data Redis |
| WX_MINIAPP_APP_ID / WX_MINIAPP_SECRET | 本店小程序的已核验配置，不复用仓库上游账号；微信登录不要求手机号 |
| WX_MP_APP_ID / WX_MP_SECRET | 本期公众号非必需，可空；如启用需另验回调和权限 |
| ENCRYPTOR_PASSWORD | 受控加密参数；如已有加密数据，先确认兼容值和迁移方案，不随意换钥 |
| ADMIN_INITIAL_PASSWORD | 服务创建新后台账号时使用的初始密码；不是数据库初始化管理员密码，初始化账号还须单独更改和检查 |
| BACKEND_PUBLIC_URL / ADMIN_UI_URL / H5_PUBLIC_URL | 已确认的 HTTPS 地址；BACKEND_PUBLIC_URL 不带末尾 /，用于保留存量支付通知路径；不能猜测域名 |
| QUARTZ_AUTO_STARTUP | 默认 false，只适合首次隔离验证；任务和后台 CPU 验证后才能启用，营业前须审查启停影响 |

模板不加载 dev/local，也不自动执行初始化 SQL。Quartz 表初始化为 never。CloudBase 账号登录态不是数据库账号、小程序 secret 或文件存储凭据，这些须分别准备。

只向容器注入清单中已审查的变量和必要平台变量；不要额外设置 Spring 配置覆盖项、启动命令或挂载未知配置。门禁检查不等于校验真实凭据、网络可达或所有最终生效值；发布时另验实际配置。缺少微信参数会拒绝启动，本模板不使用模拟登录绕过验收。

## 待确认资源与费用清单

以下为建议审阅起点，不代表采购、已开通或容量承诺。价格按国内站当前控制台报价逐项记录，不假定个人版套餐包括全部资源。

| 项目 | 建议与前置条件 | 确认/留证项 |
|---|---|---|
| 独立测试环境 | 不向名称含 prod 的现有环境直接导入测试订单 | 环境、地域、负责人、测试数据隔离 |
| 云托管 | 先评估 1 vCPU / 2 GiB、1 个常驻实例；完成压测再决定规格及扩缩容 | 开通状态、后台 CPU、最小/最大实例、空闲计费、长连接超时、冷启动、构建与镜像费用；HTTP 健康探测 /actuator/health，启动宽限按实测设置 |
| MySQL | MySQL 8 系列独立实例或现有受控实例，数据库连接池每实例最多 10 | 版本/SQL 模式、VPC/安全组、连接上限、TLS、容量与备份费用 |
| Redis | Redis 6+，支持锁、Pub/Sub 和 Streams，禁止与不相关系统混用 | VPC、ACL/TLS、持久化/淘汰策略、故障处理、容量与费用 |
| 文件存储 | 复用项目 S3 类型的腾讯 COS 适配，后台文件配置保存后才生效 | endpoint/bucket/受控密钥、最小权限、上传/下载/CORS、历史 URL、流量费用 |
| 敏感附件 | 私有桶及受鉴权的读取路径；商品图和敏感附件分开评估 | 现有文件读取接口含匿名访问路径，桶私有也不能代替应用鉴权，未验收不得上传敏感附件 |
| 备份/归档 | 云数据库备份 + 异机副本/对象存储归档；订单保存至少 3 年 | 恢复演练、SHA 校验、保留期、告警、存储费用及负责人 |
| 网络/域名 | 后台、H5、员工端 HTTPS，/infra/ws 使用 WSS | 域名归属、证书、小程序合法域名、备案要求、跨域和可信代理；仅 callContainer 不覆盖所有端 |
| 日志/告警 | 采集 stdout，日志脱敏 | 错误/不可用、支付异常、消息中断、备份失败告警入口及保留费用 |

现有文件服务的主配置在数据库中，本模板没有创建 COS 主配置，也未迁移已有图片。CloudBase 存储桶不能仅凭“已存在”就认为已接入后端。

现有后台手动备份依赖 mysql/mysqldump 和持久目录。本镜像未安装这些客户端，也未挂载备份卷；自动备份、恢复默认关闭，后台手动备份功能尚不可交付。不得将 /tmp 当长期备份。本期优先落实云数据库备份和异机恢复；若必须继续提供后台备份管理，应另行准备客户端、持久卷、受控账号并验收，不能将云平台备份等同于后台按钮可用。

## 本地验证及构建

以下命令在后端根目录执行。仅供本机验证，不会创建或部署云资源：

```powershell
python -m unittest script.tests.test_cloudbase_deployment -v
sh -n script/cloudbase/entrypoint.sh
mvn -q -DskipTests compile
docker build --file Dockerfile.cloudbase --tag old-tavern-backend:review .
```

离线脚本依赖 Python + PyYAML 和 POSIX sh（Windows 可使用 Git for Windows）。Maven 使用 JDK 17。Dockerfile 为产物构建跳过测试，不能替代构建前的相关测试；本地编译通过也不能代替镜像构建和启动。

镜像构建成功后记录 Git 版本/未提交补丁、JAR 和镜像摘要、基础镜像摘要、依赖及配置清单。当前基础镜像使用版本标签，正式发布前需解析并锁定验收过的摘要，不能将标签视为不可变锁定。所有 Maven 依赖还需按现有发布标准核对版本和来源。

如需在本机启动候选镜像，必须另行确认使用独立测试 MySQL/Redis 和受控微信配置，注入已审查变量后验证 /actuator/health；不要拿现有生产库试启动。仅验证健康摘要，不能暴露敏感运维端点。

## 上云前验收顺序与回退

1. 确认资源预算、独立测试环境和目标环境 ID；首次部署前核对云托管开通状态。完成后台 CPU 和长连接可行性验证。
2. 清点 SQL 中历史数据和账号，不直接导入全量历史初始化脚本；生成干净初始化方案，旧库按仓库规定预检迁移。备份并演练恢复，保留订单和收款历史。
3. 使用本配置构建镜像；在独立测试环境核对最终 profile、数据连接、凭据、HTTPS/WSS、静态资源、回调和敏感端点。
4. 验证两实例 WebSocket Redis 广播、断线快照恢复和账号撤销；初始单实例也要验证空闲、重建和网络故障。Redis 广播不承担订单事实持久化。
5. 审查存量 Quartz 任务、异步消息及到期通知。首轮关闭 Quartz 不代表所有后台线程均已关闭，也不代表关键任务可永久停用。
6. 完成各端目标生产构建、真机登录、扫码、下单/加单、出品、整桌线下收款、清台、越权、断网重试及告警验收。线上支付保持关闭，历史查单/回调保留并单独核验。
7. 保留旧镜像及配置、发布记录和兼容数据库迁移；应用回退复用兼容数据，禁止通过恢复旧库丢弃发布后新增订单。回退与恢复必须先在隔离环境演练。

本轮只准备配置，没有执行资源开通、购买、数据库迁移、图片上传或部署。下一步应先确认清单中的资源方案和费用，再授权开通与独立测试。

## 本轮验证记录（2026-10-28）

| 项目 | 结果与限制 |
|---|---|
| 离线部署检查 | 6 组测试通过，涵盖逐个缺失变量、profile/启动参数覆盖、HTTPS、端口、最终 JVM 参数及配置解析；使用假的 JVM，无真实服务调用 |
| Shell 语法 | sh -n script/cloudbase/entrypoint.sh 通过；脚本为 LF，目录属性固定 sh 的 LF 换行 |
| 环境文件保护 | git check-ignore 确认 environment.env 与 environment.production.env 被忽略 |
| 后端编译 | JDK 17.0.16，Maven 3.9.11，mvn -q -DskipTests compile 退出 0；首次受网络权限阻塞，受控重试后通过；日志在仓库 tmp/cloudbase-config-compile-20261028.log |
| Java 业务测试 | 本轮未运行，本轮没有更改 Java 业务逻辑；镜像构建跳过测试不代表业务测试通过 |
| Docker 镜像构建/启动 | 阻塞：本机 Docker 引擎未运行，无法连接 docker_engine；未构建或启动本候选镜像，ignore 规则未做真实 BuildKit 传输验证 |
| 云端/真机验收 | 未执行；未连接业务 MySQL/Redis，未验证微信、文件权限、后台 CPU、备份恢复、HTTPS/WSS 或真实收款 |
