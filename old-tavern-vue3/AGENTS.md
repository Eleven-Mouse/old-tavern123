# AGENTS.md（yshop-drink-vue3 后台管理端）

本文件用于约束智能体/开发者在本工程的工作方式，作用域为 `yshop-drink-vue3/` 及其全部子目录；根目录 `AGENTS.md` 的通用规则同时生效。

## 1. 基础信息

- 项目：旧约酒馆后台管理系统（`VITE_APP_TITLE=旧约酒馆管理系统`）。
- 业务范围：仅管理“旧约酒馆”这一家店，不使用多租户；租户页面、登录输入、配置与请求依赖已移除，不得重新引入租户选择、切换、套餐或租户标识；保留必要的店铺关联与角色权限。
- 技术栈：Vue 3 + TypeScript + Vite + Element Plus + Pinia + Vue Router，包管理器使用 **pnpm**。
- 代码规范工具：ESLint、Prettier、Stylelint、UnoCSS（`uno.config.ts`）。

## 2. 开发与运行

### 2.1 场景化命令矩阵

- 安装依赖：`pnpm i`
- 本地开发：`pnpm dev`（或 `pnpm dev-server`）
- 类型检查：`pnpm ts:check`
- 构建：`pnpm build:local` / `build:dev` / `build:test` / `build:stage` / `build:prod`（按模式）
- Lint：`pnpm lint:eslint`、`pnpm lint:format`、`pnpm lint:style`

### 2.2 环境配置

- 环境文件：`.env`（公共）、`.env.dev`、`.env.test`、`.env.stage`、`.env.prod`。
- 后端地址由 `VITE_BASE_URL` 指定，按环境区分；修改接口地址必须确认对应环境的 `.env.*` 文件。
- 构建模式与 `.env.*` 文件一一对应，不得混用。

### 2.3 CloudBase 后台子目录打包

- 用户仅说“打包”时，遵循根目录“默认 CloudBase 打包工作流”，将本节验证后的候选产物更新至 `upload/admin/`，同时打包后端与服务员 H5；现有其他上传目录保留。
- 本项目当前 CloudBase 后台上传至静态托管的 `/admin/` 子目录，使用 Hash 路由，访问形式为 `/admin/#/login`。仅在目标仍为此子目录时使用以下方式；目标路径改变时，先核对部署路径再调整 `--base`，不得套用旧值。
- 普通 `pnpm build:prod` 当前采用 `.env.prod` 中的 `VITE_BASE_PATH=/`，且未必启用 Hash 路由，不能直接作为 `/admin/` 的上传包。Windows PowerShell 下，在本工程目录执行以下命令，先构建到独立候选目录；该命令不发布网站，也不覆盖用户现有上传目录：

  ```powershell
  $env:VITE_ROUTER_HASH = 'true'
  node --max_old_space_size=8192 ./node_modules/vite/bin/vite.js build --mode prod --base /admin/ --outDir dist-cloudbase-admin-candidate
  Remove-Item Env:VITE_ROUTER_HASH
  ```

  如果当前终端原本已设置 `VITE_ROUTER_HASH`，应先保存并在构建后恢复原值。不得为了这个子目录构建而覆盖用户已有的 `.env.prod` 或其他环境配置。
- 构建后检查 `index.html` 的脚本、样式、图标和加载图片地址均以 `/admin/` 开头，引用文件都存在；核对产物使用 Hash 路由，并以 `/admin/#/login` 在本地浏览器验证登录页面。`index.html` 中的公共静态文件引用使用 `%BASE_URL%`，避免写死根路径。
- 更新用户指定的上传目录前先保留可恢复备份，并核对构建产物；上传时将**目录内容**放进 CloudBase 的 `/admin/`，避免多嵌套一层目录。不得未经用户授权上传或发布；构建包含当前工作区未提交的改动，交付时必须说明范围。
- `.env.prod` 当前指向后端测试地址，`prod` 构建模式不代表正式环境已验收；每次打包应核对实际 `VITE_BASE_URL`、上传地址和目标环境，不得擅自将测试地址当作正式地址。CloudBase 默认域名可能出现访问提醒或其他限制，生产使用需另行确认自定义域名；本地构建成功不能代替云端及登录链路验收。

## 3. 仓库结构与约定

- 页面：`src/views/`（按后端模块组织：`mall/`、`system/`、`infra/`、`pay/`、`mp/`、`member/` 等）。
- API 封装：`src/api/`，与后端模块一一对应；新接口必须先在 `src/api/` 定义再在页面调用。
- 组件：`src/components/`；全局配置：`src/config/`；路由：`src/router/`；状态：`src/store/`；hooks：`src/hooks/`；类型：`src/types/`；国际化：`src/locales/`。
- 路由与菜单：路由由 `src/router/` 管理，菜单权限跟随后端 `system` 模块下发。

## 4. 代码修改原则

- 默认使用 ASCII；仅在文件本身包含或确有必要时使用非 ASCII 字符。
- 保持现有代码风格与目录组织；组件优先复用 Element Plus 与 `src/components/` 既有组件，避免内联样式，优先使用主题变量 / UnoCSS。
- TypeScript：新增文件使用 TS；存量 JS 文件遵循原文件风格。改完建议跑 `pnpm ts:check`。
- 变更最小化：仅修改与任务直接相关文件；根因优先，不做无任务相关的大重构。

## 5. 验证选择规则

- 默认不自动执行全量构建；按影响面选择：
  - 改 TypeScript / 类型相关：`pnpm ts:check`
  - 改页面/组件：至少 `pnpm dev` 手测通过页面路径，说明手测要点
  - 改构建配置（`vite.config.ts`、`.env.*`、`package.json`）：跑一次 `pnpm build:local` 确认可构建
- 未执行的验证项需明确说明。

## 6. Git 提交与 PR 规范

- 提交信息第一行：`feat: <中文摘要>` 或 `fix: <中文摘要>`，不超过 72 字符，第一行后空一行。
- 正文使用中文、现在时；先 1-2 句总述，再以"主要变更包括："开头给出编号列表；使用真实换行。
- 所有变更推送到新分支后再提 PR；目标分支默认 `master`，若需改动需在 PR 描述中说明原因。
- PR 描述必须包含：变更摘要、影响范围（明确到文件/模块）、验证结果（命令或手测要点）；使用 Markdown 真实换行，禁止字面量 `\n`。
- 合并前需确保类型检查与构建通过。

## 7. Agent 执行规则

- 准上线阶段同时执行根目录交付标准。发布候选须通过 `pnpm ts:check`、`node --test tests/*.test.cjs` 及 `pnpm build:prod`，核对生产 API/上传地址与 HTTPS；日常小改仍按第 5 节选择验证范围。
- `lint:eslint`、`lint:format`、`lint:style` 当前均带自动写入参数，做只读审查时不得直接运行这些命令造成无关格式修改。
- 后台页面隐藏按钮不能替代后端权限；收款确认、退款、验券审核、工资报表和数据库恢复分别验证角色边界。平板新流程须验证员工登录及切换、令牌撤销、断网重连和快照恢复，不能只有浏览器静态截图；旧设备接口保留兼容。

- 变更最小化、根因优先、保持一致性、验证优先。
- 真实性：未完成验证不得宣称"已修复/已完成"。
- 沟通语言：默认中文；命令、路径、组件名、配置键保留原文。
- 回答时不粘贴大段文件内容，只给出关键说明与路径；变更说明包含：做了什么、在哪里做、为什么。
