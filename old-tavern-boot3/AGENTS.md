# AGENTS.md（yshop-drink-boot3 后端）

本文件用于约束智能体/开发者在本工程的工作方式，作用域为 `yshop-drink-boot3/` 及其全部子目录；根目录 `AGENTS.md` 的通用规则同时生效。

## 1. 基础信息

### 1.1 工程简介

- 技术栈：Java 17、Spring Boot 3.2.x、MyBatis-Plus、Redis、Maven 多模块（版本统一由 `yshop-dependencies` 管理，`revision=3.0.0`）。
- 架构风格：模块化单体，业务模块按 `*-api`（对外接口与 DTO）+ `*-biz`（业务实现）拆分，公共能力沉淀为 `yshop-framework` 下的 starter。

### 1.2 模块职责

- `yshop-dependencies`：BOM，统一第三方依赖版本。
- `yshop-framework`：技术组件 starter（web、security、mybatis、redis、mq、job、excel、data-permission 数据权限等），不含业务逻辑；上游 tenant 多租户组件及本项目对其依赖已移除，不得重新引入。
- `yshop-server`：唯一启动入口与运行时装配（`application*.yaml`、logback、Dockerfile）。
- 业务模块：
  - `yshop-module-system`：系统管理（用户、角色、菜单），不含租户管理能力。
  - `yshop-module-infra`：基础设施（文件、代码生成、定时任务、积木报表）。
  - `yshop-module-mall`：商城核心，内部拆分 `order`（订单）、`product`（商品/多规格 SKU）、`shop`（店铺）、`store`（门店/桌台）四个子模块，各自带 `api` + `biz`。
  - `yshop-module-member`：会员；`yshop-module-pay`：支付；`yshop-module-mp`：微信公众号；`yshop-module-message`：消息；`yshop-module-marketing`：营销（优惠券等）；`yshop-module-score`：积分；`yshop-module-express`：物流。

### 1.3 依赖方向（必须）

- 业务模块之间只允许通过 `*-api` 模块依赖（引用对方接口与 DTO），禁止直接依赖对方 `*-biz`。
- `*-biz` 依赖 `*-api`、framework starter；`yshop-server` 聚合全部模块完成装配。
- 公共业务 DTO/枚举放对应模块的 `api` 模块，避免跨模块复制粘贴。
- 禁止在 `yshop-framework` 的 starter 中引入任何业务模块的类。

## 2. 开发与运行

### 2.1 场景化命令矩阵

以下命令均在 `yshop-drink-boot3/` 目录执行：

- 全量构建：`mvn clean install -DskipTests`
- 快速编译检查：`mvn -q -DskipTests compile`
- 本地启动：`mvn -pl yshop-server -am spring-boot:run`（默认 profile `local`，端口 `48081`）
- 全量测试：`mvn test`
- 单模块测试：`mvn -pl yshop-module-mall/yshop-module-order-biz -am test`
- 容器打包：`Dockerfile` 位于 `yshop-server/`，脚本参考 `script/docker/`、`script/shell/`

### 2.2 环境与配置

- 本地依赖：JDK 17、MySQL 8、Redis 6+、Maven 3.8+。
- 初始数据脚本：`sql/yixiang-drink-open-full.sql`。
- profile 文件：`application.yaml`（公共）、`application-local.yaml`（本地）、`application-dev.yaml`。
- `-DskipTests` 仅用于低风险快速编译验证，不得替代合并前验证；PR 合并前至少保证 `mvn -q -DskipTests compile` 成功。

### 2.3 测试服务器增量 SQL 工作流（2026-11-12 已确认）

- SSH：`root@<TEST_DB_HOST>`，端口 `22`；用户已成功登录。
- MySQL：Docker 容器 `old-tavern-http-test-mysql-1`，当次镜像 `mysql:8.4.8`；业务库 `drink_open`。MySQL 登录沿用 `root -p` 交互输入密码，不将 SSH 密码视为 MySQL 密码，不在文档、命令参数或日志保存密码。
- 本地脚本目录：`D:\Project\yshop-drink\yshop-drink-boot3\sql\`；上传目录及容器内暂存目录：`/tmp/`；服务器备份目录：`/root/mysql-backups/`。
- 用户后续要求上传或执行新的增量 SQL 时，先阅读实际脚本，说明影响、前置条件、执行顺序、可否重复执行及回退方式，再按下述流程提供可复制命令，替换实际脚本名；不再重复询问已确认的连接信息。仅要求命令时只提供命令；实际远程执行以当次授权为准。
- 默认 `scp` 曾在输入密码后提示 `Connection closed`；SSH 后续登录成功。可优先尝试 `scp -O`（大写字母 O，传统 SCP 模式），但该模式传输是否成功尚无回执，不将故障原因断言为 SFTP 不兼容。

1. **本地 PowerShell 上传并登录**（将 `新增量脚本.sql` 替换为本次文件名）：

   ```powershell
   scp -O "D:\Project\yshop-drink\yshop-drink-boot3\sql\新增量脚本.sql" root@<TEST_DB_HOST>:/tmp/
   ssh root@<TEST_DB_HOST>
   ```

2. **服务器终端核对文件、容器及版本**：

   ```bash
   ls -lh /tmp/新增量脚本.sql
   docker ps --format 'table {{.Names}}\t{{.Image}}'
   ```

   文件不存在、容器变化或数据库版本不满足脚本要求时先停止核查。迁移与恢复须先在独立环境演练；不能用脚本静态检查替代演练。

3. **服务器终端备份业务库**（若当前在 `mysql>`，先 `EXIT;`；备份期间避免并发 DDL）：

   ```bash
   docker exec -it old-tavern-http-test-mysql-1 mysqldump \
     -u root -p --single-transaction --routines --triggers --events \
     --hex-blob --no-tablespaces \
     --result-file=/tmp/drink_open-before-increment.sql drink_open
   ```

   确认备份命令成功后再执行：

   ```bash
   mkdir -p /root/mysql-backups
   chmod 700 /root/mysql-backups
   BACKUP_FILE="/root/mysql-backups/drink_open-before-increment-$(date +%Y%m%d-%H%M%S).sql"
   docker cp old-tavern-http-test-mysql-1:/tmp/drink_open-before-increment.sql "$BACKUP_FILE"
   chmod 600 "$BACKUP_FILE"
   test -s "$BACKUP_FILE" && ls -lh "$BACKUP_FILE"
   ```

   任一命令失败或备份为空，禁止继续迁移；文件非空仅是基础检查，仍须按根目录要求校验备份、保存异机副本并演练恢复。

4. **服务器终端复制脚本并进入指定 MySQL 库**：

   ```bash
   docker cp /tmp/新增量脚本.sql old-tavern-http-test-mysql-1:/tmp/新增量脚本.sql
   docker exec -it old-tavern-http-test-mysql-1 mysql --default-character-set=utf8mb4 -u root -p drink_open
   ```

5. **在 `mysql>` 中预检、执行和后验**：

   ```sql
   SELECT DATABASE(), VERSION();
   ```

   确认目标为 `drink_open`，先单独执行本次脚本对应的只读预检；预检不符合条件就停止。预检查询返回异常记录不会自动阻止脚本继续，不能直接以 `SOURCE` 代替预检。通过后再执行：

   ```sql
   SOURCE /tmp/新增量脚本.sql;
   ```

   逐项检查输出，无 `ERROR` 后再执行脚本对应的字段、索引、数据一致性等后验查询，记录结果与部署顺序。脚本中途报错时先核对实际已生效部分及幂等性，禁止盲目重跑；DDL 通常隐式提交，不能承诺事务回滚。

- 本次 `20261112-table-merge-release.sql` 的特定检查：执行前查询 `yshop_table_business_session` 中同一 `table_id` 是否有多条 `closed_time IS NULL AND deleted=0` 的记录（应为空）；执行后检查 `yshop_table_session.business_session_id` 存在，非空绑定没有对应营业会话的关联查询应为空。先迁移再部署兼容版本；回退保留新增列和业务历史，不以旧备份覆盖发布后新增订单。这些检查不能直接套用于其他增量脚本。
- 当前只确认 SSH 登录、容器信息和用户提供的库名，尚未收到本次备份、迁移及后验成功的回执；不得将此工作流记录写成已完成迁移。

### 2.4 CloudBase 后端打包

- 用户仅说“打包”时，同时遵循根目录“默认 CloudBase 打包工作流”；后端默认输出 `upload/backend/` 源码构建包，不将常规本地 JAR 作为云端上传产物。
- 本机已验证的 JDK 17 路径为 `D:\Environment\JDK17\ms-17.0.16`，先核对其 `bin/java.exe` 存在；不能只设置到上一级 `JDK17`，也不能默认采用 PATH 中的 JDK 21。在后端目录执行（临时环境变量用完恢复原值）：

  ```powershell
  $env:JAVA_HOME = 'D:\Environment\JDK17\ms-17.0.16'
  $env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
  mvn -B -ntp -pl yshop-server -am package -DskipTests
  python -m unittest script.tests.test_cloudbase_deployment -v
  ```

- package 通过不代表测试通过，另运行本次变更涉及的测试。Maven 多模块指定测试类时可使用 `-Dsurefire.failIfNoSpecifiedTests=false`，避免无目标测试的依赖模块误报；在记录中明确测试范围及跳过情况。
- 依据 `Dockerfile.cloudbase.dockerignore` 与 `script/cloudbase/README.md` 筛选源码，在全新候选目录保留根 `pom.xml`、`lombok.config`、所有必需 `yshop-*` Maven 模块，以及 `script/cloudbase/` 下的 `application.yaml`、`logback.xml`、`entrypoint.sh`、`maven-settings.xml`。将 `Dockerfile.cloudbase` 复制为 `Dockerfile`，将专用 ignore 复制为 `.dockerignore`，保证 CloudBase 使用默认 Dockerfile 名时仍保留过滤规则。
- 排除 target、测试源码、开发配置、环境文件、证书密钥、IDE/Agent 私有目录和日志等非构建文件；镜像仍由 Dockerfile 替换公共 application 配置，不能把旧 application 配置或真实凭据打入包。保留 entrypoint 的 LF 换行，上传前检查配置及源码中的凭据风险。
- 候选核验后按根目录规则备份旧包、更新 `upload/backend/`。保留 CloudBase 所需受控环境变量及显式 `SPRING_PROFILES_ACTIVE=prod` 要求；不因打包擅自修改云端配置。Docker 引擎不可用时分别记录“源码打包通过”与“镜像构建/启动未验证”。

#### Maven 插件下载限流处理（2026-11-12 已确认）

- 本次 CloudBase 构建日志确认：`flatten-maven-plugin:1.5.0` 从 Maven Central 下载时收到 `429 Too Many Requests`，构建在业务代码编译前失败。遇到类似问题先看完整日志的第一处实际错误；不能将仓库限流归因于业务代码，也不能用构建日志解释运行中接口的 500，后者须另查应用日志。
- 云端构建固定使用 `script/cloudbase/maven-settings.xml`，将 `central` 映射到 `https://maven.aliyun.com/repository/public`，同时覆盖普通依赖与构建插件，保留项目其他仓库。仅在 POM 中配置 `<repositories>` 不足以覆盖插件下载；不修改本机全局 Maven 设置、不关闭 HTTPS 证书校验。
- `Dockerfile.cloudbase` 的 Maven 命令须保留 `-s script/cloudbase/maven-settings.xml` 和 `-Daether.connector.http.retryHandler.count=5`；429/503 的退避及 `Retry-After` 遵循 Maven 原生解析器默认策略，不用无间隔循环反复构建。
- 上传白名单必须包含 `maven-settings.xml`。更新打包流程时同步源码 Dockerfile、专用 ignore、候选目录和实际 `upload/backend/`；备份被替换文件，并更新 `upload/release-files.json` 中受影响文件的大小与 SHA-256。不能只修改临时目录，或在交付中仍指向未更新的上传包。
- 用户重新发布时须重新上传更新后的 `upload/backend/` 目录内容，以该目录为构建上下文并选择根 `Dockerfile`；只重试此前上传的旧构建包不会带入修复。打包与本地验证不构成自动上传或部署授权。
- 本次已用全新本地 Maven 缓存验证插件 POM/JAR 经 `cloudbase-central-mirror` 下载并成功执行，部署配置离线检查 6 项通过；这些证据不代表云端镜像已构建、应用已启动或并桌接口已恢复。云端重建结果须单独留证。

## 3. 编码规范

### 3.1 命名规范

- 类名：`PascalCase`；方法/字段：`camelCase`；常量：`UPPER_SNAKE_CASE`。
- 遵循工程既有分层命名：Controller、Service、ServiceImpl、Mapper、DO、`*RespVO`/`*ReqVO`/`*PageReqVO`。
- Lombok 全局启用（`lombok.config`），DO/VO 使用注解简化；对象转换优先使用 MapStruct。

### 3.2 分层边界

- Controller 仅做参数校验、协议转换、响应组装，不承载业务规则。
- Service 承载业务用例编排；核心业务规则沉淀在 Service/领域对象中，不堆在 Controller。
- Mapper 使用 MyBatis-Plus（`BaseMapperX` 等），复杂查询优先 QueryWrapper/LambdaQueryWrapper，与存量写法保持一致。
- 本项目仅服务“旧约酒馆”单店，不使用多租户；新增业务代码、接口与表结构不得引入 `tenantId` / `tenant_id`、租户上下文或租户隔离逻辑，不得以启用多租户作为功能实现前提。
- 存量租户依赖按根目录“单店与无多租户约束”处理，调整前先核对装配、鉴权与数据访问链路；角色权限和数据权限继续保留，由现有机制处理，不得随租户逻辑一并移除或绕过。
- 新增代码必须符合上述边界；存量代码按"触及即治理"原则逐步收敛，不做无任务相关的大重构。

### 3.3 存量接口保护（强制）

- 原代码接口（Controller REST 接口、`*-api` 模块暴露的接口）非必要不要改动；优先通过新增端点、新增字段、新增方法实现需求。
- 确实必须改动原接口时，禁止直接修改，先梳理整条调用链路并输出影响范围报告，经用户确认后再实施。梳理需覆盖：
  1. 后端定义位置（Controller/Service 及所在模块）与内部调用方（其他业务模块通过 `*-api` 的引用、定时任务、MQ 监听器等）；
  2. 各端调用点（`yshop-drink-vue3/src/api/`、`yshop-drink-uniapp-vue3/api/` 及对应页面使用处）；
  3. 影响结论：受影响页面/功能清单、入参/出参/行为变化带来的兼容性风险、建议的兼容方案（如保留旧接口、新增 v2 端点）。
- 该规则同样适用于 `*-api` 模块中的 DTO 字段增删改：字段是跨模块与跨端契约，变更前先按上述流程梳理引用点。

### 3.4 设计原则

- DRY / KISS / YAGNI / 单一职责；优先简单可维护方案。
- 变更最小化：仅修改与任务直接相关文件；根因优先，避免表层补丁。

## 4. 测试规范

- 测试框架：JUnit 5 + `spring-boot-starter-test`（`yshop-spring-boot-starter-test` 提供基类）。
- 命名：`*Test` 或 `*Tests`。
- 变更对应策略：
  - 改业务逻辑：优先新增/更新单元测试。
  - 改接口、装配、配置：补最小集成测试或明确手测步骤。
  - 纯文档、注释、无行为改动：可免测，但需在 PR 中说明。
- 外部依赖（MySQL/Redis/Kafka/微信 API/支付渠道/打印服务）必须 mock/stub，禁止真实联网调用。
- 缺陷修复且有明确复现路径时，先补失败用例防回归，再修复。

## 5. 提交与评审规范

### 5.1 Commit Message 规则

- 第一行格式：`feat: <中文摘要>` 或 `fix: <中文摘要>`；文档/重构/脚本类改动同样归入这两类前缀。
- 长度限制：第一行不超过 72 字符；第一行后必须空一行。
- 正文使用中文、现在时；先 1-2 句总述，再以"主要变更包括："开头给出编号列表。
- 必须使用真实换行，禁止使用字面量 `\n` 作为换行。

### 5.2 分支与 PR 规则

- 所有变更推送到新分支后再提 PR，不直接提交 master。
- PR 描述必须包含：
  1. 变更摘要：目标与收益。
  2. 影响范围：明确到模块或文件。
  3. 验证结果：执行命令或手测要点。
  4. 若涉及配置改动（`application*.yaml`、`pom.xml`、`Dockerfile`）：说明用途与可能影响的部署/运行环境。
- 合并前需确保编译通过。

## 6. 安全与合规

- 禁止提交密钥、令牌、真实端点与生产敏感数据；连接信息通过环境变量或未跟踪的本地配置注入。
- 日志输出不得包含用户手机号等敏感明文；对外共享日志前必须脱敏。
- 按 profile 校验数据库、Redis、第三方服务配置，避免误连生产。

## 7. Agent 执行规则

- 准上线阶段同时执行根目录交付标准。后端发布必须使用经过审查的生产配置，禁止模拟身份、固定短信验证码和开发控制台直接暴露公网；生产配置检查须覆盖最终生效值与启动参数。
- 订单、收款、退款、验券、权益相关修改须验证幂等、金额、权限、事务及并发；H2/mock 通过后仍需在独立 MySQL/Redis 环境验证关键锁与唯一约束，真实渠道另行授权联调。
- SQL 变更提供执行顺序、前置条件、重复执行策略和回退/补偿说明；迁移及恢复演练不得连接真实营业库。发布保留构建、测试及迁移记录，编译通过不能替代支付、登录与跨端验收。
- 接口影响报告覆盖独立服务员端 `yshop-drink-staff-uniapp-vue3/api/` 和后台平板，不限于前述后台与顾客端。

- 变更最小化、根因优先、一致性（保持现有风格，不引入无必要框架/大重构）。
- 验证优先：先运行最相关验证，再逐步扩大。
- 真实性：未完成验证不得宣称"已修复/已完成"。
- 沟通语言：默认中文；命令、路径、类名、配置键保留原文。
- 回答时不粘贴大段文件内容，只给出关键说明与路径；变更说明包含：做了什么、在哪里做、为什么。
