# AGENTS.md（服务员端）

本文件作用于本目录及全部子目录，与根目录规则共同生效。

## 工程与边界

- 2026-11-11 更新：首次点单、加单和代客点单由服务端自动接单；调酒师只制作与出品，服务员直接改单无需调酒师审批。桌台操作提供可见入口；收款后保留待清台，清台校验营业会话。下文人工确认点单的旧描述以本条及根目录最新规则为准；代码完成不等于真实营业验收。

- 独立 UniApp + Vue 3 JavaScript 工程，使用 HBuilderX 编译；`package.json` 当前仅声明运行依赖，没有 dev/build/test 脚本。
- `pages/` 为页面，`api/staff.js`、`api/social-reward.js` 为请求入口，`utils/` 为规格与同步逻辑，新增页面同步注册 `pages.json`。
- 仅服务旧约酒馆单店，不引入租户或顾客选店流程；保留员工身份、角色权限、桌台凭证与订单归属校验。
- 已确认的目标：服务员保留代客点单、按商品数量逐杯确认上桌，以及按权限核对实际到账后确认线下收款；服务员不确认订单、不操作制作或出品，不计调酒师杯数。调酒师在平板以个人员工账号确认订单并完成出品。接待收款呼叫不等于确认到账，平台券待核对不等于核销成功或可抵扣。
- 当前代码已有逐商品上桌入口，但新职责、权限和逐杯上桌仍须实施并验证；不得将目标规则当作已上线功能。具体状态与同步要求遵循根目录“堂食出品与上桌规则”。

## CloudBase 服务员 H5 打包

- 用户仅说“打包”时，遵循根目录“默认 CloudBase 打包工作流”，默认编译服务员 H5 至 `upload/staff/`，不是微信小程序。`manifest.json` 中 H5 路由须为 Hash、base 为 `/staff/`；上传目录内容到静态托管 `/staff/`，避免多嵌套一层。
- 本机已验证的 HBuilderX 根目录为 `E:\HBuilderX.5.26.2026091802\HBuilderX`。编译前核对路径、内置 Node、Vue3 Vite 编译器及 Sass 插件实际存在；工具迁移时先查实际安装路径，不因旧路径失败直接认定未安装。使用全新候选目录，以下命令在 HBuilderX 的 `plugins/uniapp-cli-vite/` 目录运行，环境变量用完恢复原值：

  ```powershell
  $env:HX_APP_ROOT = 'E:\HBuilderX.5.26.2026091802\HBuilderX'
  $env:UNI_HBUILDERX_PLUGINS = "$env:HX_APP_ROOT\plugins"
  $env:UNI_INPUT_DIR = 'D:\Project\yshop-drink\yshop-drink-staff-uniapp-vue3'
  $env:UNI_OUTPUT_DIR = "D:\Project\yshop-drink\tmp-cloudbase-staff-$(Get-Date -Format 'yyyyMMdd-HHmmss')"
  $env:UNI_PLATFORM = 'h5'
  $env:NODE_ENV = 'production'
  & "$env:HX_APP_ROOT\plugins\node\node.exe" "$env:HX_APP_ROOT\plugins\uniapp-cli-vite\node_modules\@dcloudio\vite-plugin-uni\bin\uni.js" build -p h5
  ```

- `UNI_PLATFORM=h5` 必须在启动编译器前设置，配合 HBuilderX 根目录及插件目录使 Sass 正确解析；仅传 `-p h5` 曾误报 Sass 插件未安装。不能为此误删插件、盲目重装依赖或改业务样式。
- 核对 `api/staff.js`、`api/social-reward.js` 的 production 地址均为根目录已确认测试后端；编译日志成功且候选 index、assets/static、子目录路径和登录页验证通过后，先备份旧包再更新 `upload/staff/`。回归命令沿用下节，结果写入本次打包说明。

## 修改与验证

- 遵循既有 Vue/JS 风格，最小修改；涉及旧接口先按根目录规则梳理后端、后台、顾客端、服务员端和平板影响，再经确认实施。
- 自动回归执行 `node --test tests/*.test.cjs`；不能替代 HBuilderX 目标平台编译、真机及跨端联调。部分回归依赖相邻后台工程的 node_modules，需预先安装相应依赖。
- 发布前核对两个 API 文件的生产地址一致、HTTPS/WSS 可达，入口二维码和员工账号权限有效；不得使用开发地址或测试账号营业。
- 改订单与收款至少验证：逐杯部分上桌、已出品数量约束、多人并发、重复点击、响应丢失重试、过期版本、跨角色越权、断网恢复、清台后历史订单和多端状态同步；不自动重试未知结果的资金操作。
- token、手机号及支付数据不写入普通日志；员工同步的 WebSocket URL 不携带令牌。退出/失效时清理员工登录态并停止原身份同步。
- 执行根目录准上线标准，明确区分本地模拟、真机验收与真实平台联调；不在未获授权时发起真实支付、短信或核销，不改写真实营业数据。
