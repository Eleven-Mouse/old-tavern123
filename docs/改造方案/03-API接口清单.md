> 2026-10-29 会员办理业绩：新增后台 `GET /order/member-performance`（`customer:attribution:query`）、`GET /order/member-performance/owner`（`member:user:query`）、`GET /member/operation/refund-remaining`（`member:operation:refund`）和员工本人 `GET /staff/payroll/me/member-performance`（`salary:self:query`）。员工身份由服务端确定。原会员提交与退款路径及参数保留：新办理保存归属快照，退款支持多次并按累计实收限制；旧成功请求重放不回填历史。上线前先执行 `20261029-member-performance.sql` 并验证迁移，退款仅登记已核实的线下事实。

> 2026-10-27 实时上下班：新增管理端 `/order/work-shifts/active`（GET）、`/start`（POST，employeeId/requestId）及 `/{id}/finish`（POST，expectedVersion），均要求 `salary:attendance:manage`。实际上下班时间由服务端生成，不接收客户端时间；下班同事务生成原待确认出勤，确认后计薪。在岗查询不受历史日期筛选影响，相关工资期间仍在岗时阻止按零工时生成/确认工资。原补录、工时查询、确认接口与响应契约不变；顾客、服务员和平板无新调用。数据库先执行 `20261027-realtime-work-shifts.sql`，再部署并重启后端。

> 2026-10-27 薪酬三入口简化：新增只读 `GET /admin-api/order/payroll-statements/export?month=YYYY-MM&employeeId=`，同时要求工资查询与导出权限；导出保存工资单的员工月汇总、各版差额、最新逐晚核算及实际出勤，不使用旧试算金额。原接口契约不变，顾客/员工/平板无调用调整。详见 `docs/审查报告/薪酬报表三入口简化与验证-20261027.md`。

# API 接口清单（新增/变更）

> 2026-11-12 搬迁式并桌：新增 `POST /app-api/staff/dine-order/table-operation/merge-and-release`（`order:dine-order:table-op`）与 `POST /admin-api/dine-order/table-operation/merge-and-release`（`store:table:operate`）。请求携带 `action=MERGE`、双方桌 ID、双方预期营业会话 ID、订单版本映射、请求编号和原因，返回目标主订单 ID；服务员使用新端点，后台按钮保持禁用。原并桌端点语义保留。扫码响应不增加敏感字段；凭证在服务端绑定营业会话，关闭的并桌凭证及未绑定的历史凭证不再提供猜测式账单读取。详见《并桌释放原桌-实施与验证-20261112.md》。

> 2026-11-11 自动接单与桌台操作：首次点单、加单在原成功响应结构下直接进入 20 待制作，服务员代客及新版离线补交同样处理。新增 `POST /app-api/staff/production/orders/{id}/item-op-v2`（原明细调整内容 + expectedVersion/expectedTableId/requestId，按 edit/refund/gift-approve 等原细分权限校验）；新增 `POST /app-api/staff/dine-order/table-operation/clear-v2`（tableId/expectedSessionId/requestId，table-op 权限）。员工预览增加 businessSessionId，权限响应增加 tableOp；旧端点和封装保留。收款后桌台状态 6，显式清台后释放；新调酒师界面移除人工接单入口。调用范围、兼容、预检和验证见 [实施记录](./堂食自动接单与服务员桌台操作-20261111.md)。

> 2026-11-03 主订单批次桌台操作：新增后台 `GET /order/dine-order/table-operation/v2/preview`
> 和 `POST /order/dine-order/table-operation/v2`，权限均为 `store:table:operate`。新接口支持主单批次并桌、按商品数量分桌及逐项 `servedQuantity` 实际归属确认；并桌需同时提交源、目标主单版本。原 `/table-operation/preview` 和 `/table-operation` 的入参、出参与旧模型行为保留，遇主单批次并桌/分桌时引导使用 v2；换桌行为不变。顾客端、服务员端和平板不直接调用新端点。

> 2026-10-27 薪酬页面优化：新增只读 `GET /admin-api/order/payroll-statements/workspace?month=YYYY-MM`，权限沿用 `salary:report:query`。批量返回所选营业月工资单的轻量字段、有效发放净额、未关闭异议数及最近有效员工核对标记，不返回完整来源快照，避免页面逐单请求详情。原列表、详情和全部写接口契约不变；工资计算、冻结、补差和幂等规则不变，顾客/服务员/平板无调用改动。

## 2026-10-26：出杯事实、工资单及本人对账

本批只新增端点，保留原 `/order/analysis/production-cups`、`/order/work-payroll/*` 和 reporting 接口契约；当前出杯页改用出品事实查询。

| 端 | 接口 | 权限与行为 |
|---|---|---|
| 后台 | GET `/order/production-statistics` | `order:production-cups:query`；营业日起止日期，返回实际制作员工、杯数、待核对数量及出品来源，不返回工资 |
| 后台 | GET `/order/payroll-statements`、`/{id}` | `salary:report:query`；列表可按employeeId筛选，详情含来源快照、核对记录及人工发放情况 |
| 后台 | GET `/order/payroll-statements/policy`、`/profiles`；POST `/profiles` | `salary:attendance:manage`；读取启用政策，追加按营业日生效的工时/主调奖金资格 |
| 后台 | POST `/order/payroll-statements` | `salary:statement:manage`；employeeId、month，创建/更新草稿，冻结后的新单只算差额及未结算奖励 |
| 后台 | POST `/order/payroll-statements/{id}/submit`、`/return` | `salary:statement:manage`；version、reason；提交核对或退回 |
| 后台 | POST `/order/payroll-statements/{id}/approve`、`/issues/{issueId}/resolve` | `salary:statement:approve`；version、reason；审核冻结或记录异议处理；禁止审核自己的工资单 |
| 后台 | POST `/order/payroll-statements/{id}/payments` | `salary:payment:manage`；requestId、amount、paidDate、reference、reason；人工登记实际发放，同编号不同参数拒绝 |
| 后台 | POST `/order/payroll-statements/{id}/payments/{paymentId}/reverse` | `salary:payment:manage`；requestId、reason；误登记冲正，保留原记录 |
| 后台 | POST `/order/payroll-statements/{id}/payments/resolve-request` | `salary:payment:manage`；requestId、reason；同锁查验原请求，已入账返回PAY，未入账则留下CANCEL_PAY标记阻止迟到请求 |
| 员工 | GET `/staff/payroll/me`、`/{id}` | `salary:self:query`；登录身份确定员工，不接受自选身份；员工看不到草稿和他人工资 |
| 员工 | GET `/staff/payroll/me/performance` | `salary:self:query`；复用归属业绩服务，employeeId强制覆盖为本人，06:00营业日及已结账消费规则不变 |
| 员工 | POST `/staff/payroll/me/{id}/check`、`/issues` | `salary:self:query`；version、reason；本人核对及提交异议，不自动确认到账 |

后台前缀为 `/admin-api`，员工前缀为 `/app-api`。顾客和平板不调用新增工资接口；平板继续写原出品事件。消费提成规则另定，不开放储值或自动转账；活动截图仍通过原服务员入口提交、管理员人工审核。

> 会员取消返还补充：现有堂食状态推进接口的请求/响应保持不变，`10/20 → -10` 时在同一事务调用新增模块接口 `MemberPromotionGiftReturnApi`。促销额度按原来源/期限返还，过期部分不可用；历史无分摊时取消成功但生成待人工核对流水和运营提醒，不自动补发。只覆盖全单取消，不改变部分退款接口。
> 经用户追加确认，旧商城 `/app-api/order/order/cancel` 在服务层拒绝堂食订单，避免退库存/逻辑删除绕过状态机；非堂食订单契约不变。内部延迟取消调用同样受此保护。影响链路见《取消促销权益返还验收》。

> 前缀约定：`/app-api` = 顾客端 + 服务员端（H5）；`/admin-api` = 管理后台 + 平板出品屏。
> 认证：员工、后台、平板使用 Header `Authorization: Bearer <token>`（基座 OAuth2 Token）；顾客扫码端使用短期桌码会话令牌，不能以裸 `tableId` 作为授权依据。
> 需求文档 5.1 的 `/api/...` 映射到 `/app-api/...`，管理类接口映射到 `/admin-api/...`。

## 一、桌台（阶段1）

| 接口 | 方法 | 说明 | 权限/端 |
|------|------|------|---------|
| `/app-api/table/scan?qrToken=` | GET | 扫桌码解析：返回 `shopId`、桌号/状态/当前订单摘要和短期桌码会话令牌；客户端按 `shopId` 自动加载门店，不走定位或门店选择；空台自动开台 | 顾客端，无需登录 |
| `/app-api/table/list` | GET | 桌台列表及实时状态 | 服务员端 |
| `/app-api/table/operate` | POST | 换桌/并桌/分桌/清台 `{action, tableId, fromTableId, orderId, reason}` | 服务员端 `table:operate` |
| `/admin-api/table/page` | GET | 桌台分页（管理端） | `table:query` |
| `/admin-api/table/create` | POST | 新增桌台（桌号规则校验 A01…） | `table:create` |
| `/admin-api/table/update` | PUT | 编辑 | `table:update` |
| `/admin-api/table/delete` | DELETE | 删除（有未结订单则拒绝） | `table:delete` |
| `/admin-api/table/qrcode?tableId=` | GET | 单个桌码图片（PNG base64） | `table:qrcode` |
| `/admin-api/table/qrcode/batch-export` | GET | 批量导出桌码（zip，可打印） | `table:qrcode` |
| `/admin-api/table/qrcode/reset?tableId=` | PUT | 重置桌码（更换 qr_token，旧码失效） | `table:qrcode` |

## 二、点单与订单（阶段1/2）

| 接口 | 方法 | 说明 | 变更类型 |
|------|------|------|---------|
| `/app-api/dine-order/submit` | POST | 新建堂食订单：`{tableSessionToken, items, requestId}`；后端校验会话，每次提交均创建独立订单并置 `orderState=10` | 新增，**不改**旧下单接口 |
| `/app-api/dine-order/guest/submit` | POST | 扫码顾客免登录下单：必须携带 `{tableId, tableSessionToken, requestId, productId, spec, number}`；后端强制堂食、线下支付且不接收手机号/优惠券。匿名订单以 `uid=0` 标识 | 新增，顾客端无需登录 |
| `/app-api/dine-order/guest/current` | GET | 读取有效桌码会话对应桌台的进行中订单；仅用于本桌订单进度展示 | 新增，顾客端无需登录 |
| `/app-api/dine-order/guest/detail` | GET | 读取本桌指定订单详情：`{orderId, tableId, tableSessionToken}`；桌码会话失效后拒绝访问 | 新增，顾客端无需登录 |
| `/app-api/dine-order/add-items` | POST | 顾客加单：`{tableId, tableSessionToken, items, requestId}`，在同一营业会话创建一笔独立未结账订单 | 新增 |
| `/app-api/dine-order/list?scope=&page=&limit=` | GET | 我的堂食订单列表（时间倒序）：`scope` 0 当前订单（10~60）/ 1 历史订单（70/-10/-20）；返回含 `orderState`、`orderStateTitle`、`tableCode` | 新增 |
| `/app-api/order/detail/{key}` | GET | 存量详情接口，仅**新增返回字段**：`dineType`、`orderState`、`orderStateTitle`、`tableCode`；堂食单 `statusDto.title` 覆盖为新状态机标题 | 存量，只增不改 |
| `/app-api/dine-order/detail?orderId=` | GET | 顾客查询堂食订单与状态；仅允许当前桌码会话访问 | 新增 |
| `/app-api/staff/dine-order/submit` | POST | 服务员代客下单：`{tableId, items, requestId}` | 新增，员工角色 |
| `/app-api/staff/dine-order/submit-with-member` | POST | 代客下单参数增加 `memberId`；校验启用会员，复用等级折扣和促销权益抵扣 | 员工角色；匿名下单仍保留 |
| `/app-api/staff/dine-order/add-items-with-member` | POST | 携带 `memberId` 为本桌创建关联会员的加单 | 员工角色 |
| `/app-api/staff/dine-order/{id}/bind-member` | POST | `{memberId, expectedVersion, requestId}`：匿名堂食订单结账前补绑会员，应用折扣及促销权益；同会员重试不重复扣减，禁止更换会员 | 员工角色 |
| `/app-api/staff/dine-order/{id}/confirm` | POST | 待确认→已下单 | 新增，服务员/主调 |
| `/app-api/staff/dine-order/{id}/state` | POST | 状态推进：`{targetState, expectedVersion, requestId, reason?}`；仅允许合法迁移 | 新增，按权限限制 |
| `/app-api/staff/dine-order/{id}/item-op` | POST | 明细退单/赠饮/换酒/改备注：`{itemId, op, reason, newProductId?, requestId}`，写操作流水 | 新增 |
| `/app-api/staff/dine-order/{id}/drink-benefits` | GET | 按 `itemId` 查询当前订单可核销的会员赠饮权益 | 新增 |
| `/app-api/staff/dine-order/{id}/drink-benefit/redeem` | POST | `{itemId, configId, requestId}`，每订单最多核销一次并加一份零价赠饮 | 新增 |
| `/app-api/staff/dine-order/{id}/settlement-preview` | GET | 返回应收快照与商户收款码展示配置；不改变订单状态 | 新增 |
| `/app-api/dine-order/checkout/offline` | POST | 顾客在已上桌状态选择线下支付，通知服务员并进入待结账 | 新增 |
| `/app-api/dine-order/checkout/preview` | GET | 凭桌台会话读取当前应付金额快照 | 新增 |
| `/app-api/dine-order/checkout/online` | POST | 顾客在已上桌状态选择微信或支付宝；创建支付请求，到账以后由回调结账 | 新增 |
| `/app-api/dine-order/checkout/online/reconcile` | POST | 凭桌台会话查单；已支付且金额匹配时补结账，返回 `SETTLED/CLOSED/PENDING/OFFLINE` | 新增；客户端支付结果不能代替查单 |
| `/app-api/dine-order/checkout/online/switch-offline` | POST | 先查单、未支付则关单并复查；只有确认已关闭才转线下并呼叫服务员 | 新增；交易不存在、超时、处理中均不得直接转线下 |
| `/admin-api/dine-order/receipts/page` | GET | 按到账时间、支付方式、订单号和桌号查询已结账收款记录，返回分页及全部匹配记录的渠道汇总 | 新增；复用 `order:dine-order:query` 权限，按登录门店隔离 |
| `/admin-api/dine-order/receipts/export` | GET | 导出相同筛选条件下全部收款记录，含金额来源、到账时间、线下确认人 | 新增；复用 `order:dine-order:export` 权限 |
| `/app-api/staff/dine-order/{id}/confirm-offline-payment` | POST | `{expectedVersion, requestId}`：确认到账，写确认人/时间/应收快照，调用既有线下支付能力后清台 | 新增；不把收款码展示误当支付结果 |
| `/app-api/staff/dine-order/table/{tableId}` | GET | 返回同桌全部进行中堂食订单及各自明细、状态和版本；服务员端不得再依赖 `currentOrderId` 只展示一笔 | 新增，员工角色 |
| `/admin-api/dine-order/page` | GET | 堂食订单分页、导出与审计查询 | 新增，管理端 |
| `/admin-api/dine-order/{id}/table-operation` | POST | 换桌/并桌/分桌/转台：`{action, sourceTableIds, targetTableIds, itemAllocations, reason, requestId}` | 新增；服务层原子校验 |
| `/admin-api/dine-order/page` | GET | 堂食订单分页（按桌号/状态筛选） | 新增 |
| `/admin-api/dine-order/{id}/state` | POST | 后台状态推进：`{targetState, expectedVersion, requestId, reason?}` | 新增，`order:dine-order:operate` |
| `/admin-api/dine-order/{id}/confirm-offline-payment` | POST | 后台确认到账：`{expectedVersion, requestId}` | 新增，`order:dine-order:settle` |
| `/admin-api/dine-order/table/{tableId}/settlement-preview` | GET | 汇总同桌全部未结堂食订单，返回各单版本、状态与总应收；仅全部待结账时可确认 | 新增，`order:dine-order:settle` |
| `/admin-api/dine-order/table/{tableId}/confirm-offline-payment` | POST | `{expectedVersions, requestId}`：同一事务内确认同桌全部订单到账并清台 | 新增，`order:dine-order:settle` |
| `/admin-api/dine-order/{id}/operation-log` | GET | 订单操作流水（退单/赠饮/改价/抹零，操作人/时间/原因） | 新增（数据写现有 `yshop_store_order_status`） |

### 堂食订单状态机（`order_state`）

```
10 待确认 → 20 已下单 → 30 制作中 → 40 已出品 → 50 已上桌 → 60 待结账 → 70 已结账
   ↓                                                             ↑
 -10 已取消                                          （confirm-offline-payment 后 60→70）
 明细级退单不改变主单状态；全部有效明细退回后才允许整单 → -20 退单（店长审核）
```

所有写接口必须接收 `requestId` 并在服务端做幂等去重；状态推进还必须比较 `expectedVersion`。服务端写入 MySQL 成功后才发布 WebSocket 事件。

## 三、验券（阶段3 · 重点）

| 接口 | 方法 | 说明 |
|------|------|------|
| `/app-api/staff/voucher/check` | POST | `{voucherCode, platform(auto=自动识别), tableSessionId, orderId, amount, requestId}`；当前平台未接通正式核销，仅登记动作 5（待核对），amount 是申请金额，不抵扣订单、不更新券已用额或成功状态；重试复用 requestId。后续授权核销须以平台核销凭证为准 |
| `/app-api/staff/voucher/pre-check` | POST | 仅验证不核销：返回券面信息、剩余可核销额与关联桌台选择；不写抵扣 |
| `/app-api/staff/voucher/history` | GET | 当日核销记录（券码脱敏） |
| `/admin-api/voucher/page` | GET | 核销记录分页（按平台/日期/服务员/桌号筛选） |
| `/admin-api/voucher/redeem/cancel` | POST | 取消某次核销（店长）：`{redeemLogId, reason, requestId}`，事务内回退该次订单抵扣并刷新券累计状态 |
| `/admin-api/voucher/import` | POST | 批量导入券码（Excel：券码/平台/商品名/金额/有效期） |
| `/admin-api/voucher/product/sync` | POST | 触发平台商品同步（已对接平台） |
| `/admin-api/voucher/stats` | GET | 验券统计：按平台/日期/商品/服务员 |
| `/admin-api/voucher/reconcile/pending` | GET | 待对账清单（已核销但平台未回传确认） |
| `/admin-api/voucher/export` | GET | 对账 Excel 导出（含券码/金额/核销状态/平台回传状态） |

### 平台适配层（后端 SPI）

```
co.yixiang.yshop.module.voucher.platform.VoucherPlatform  (接口)
  ├── DouyinVoucherPlatform   /admin-api/platform/douyin/sync|verify   → 抖音开放平台
  ├── DianpingVoucherPlatform /admin-api/platform/dianping/sync|verify → 大众点评开放平台
  └── MeituanVoucherPlatform  /admin-api/platform/meituan/sync|verify  → 美团开放平台
```

- 平台配置统一存新增 `yshop_voucher_platform_config`；密钥加密存储、接口脱敏、日志严禁输出
- `verify()` 未配置凭证时抛 `NOT_CONNECTED`，上层自动降级为"本地记录待核对"（验收第 16 条模式）
- 券码来源识别：前缀规则表 + 平台字段双重确认

## 四、会员（阶段4）

| 接口 | 方法 | 说明 |
|------|------|------|
| `/app-api/staff/member/find?mobile=｜memberCode=` | GET | 服务员端识别会员（手机号/会员码），返回等级/权益/赠送权益额度/即将到期列表；手机号按权限脱敏展示 |
| `/admin-api/member/level/*` | CRUD | 等级管理（普通/熟客/VIP/暗夜合伙人，升级规则/折扣） |
| `/admin-api/member/gift/create` | POST | 登记赠送权益额度 `{memberId, amount, source, expireTime, reason}`；不可充值、提现、转赠或兑换现金 |
| `/admin-api/member/gift/page` | GET | 赠送金额列表（含即将到期筛选 7/3/1 天） |
| `/admin-api/member/gift/expiring` | GET | 兼容旧接口：`days=7/3/1`，查询对应自然日到期的促销权益 |
| `/admin-api/member/gift/expiry-reminders` | GET | 新提醒快照；省略 `days` 查询今天至第7天，`days=0..7` 查询对应自然日，排除已过期、已用完权益 |
| `/app-api/staff/member/expiry-reminders` | GET | 员工端使用相同提醒快照；支持登录后或刷新时恢复到期列表 |
| `/admin-api/member/gift/coupon-expiry-reminders` | GET | 已领取、未使用且未过期会员优惠券；`days` 与权益提醒一致，不含第三方平台券 |
| `/app-api/staff/member/coupon-expiry-reminders` | GET | 员工端优惠券到期列表 |
| `/app-api/member/benefit/coupon-expiry-reminders` | GET | 仅返回当前登录会员本人的到期优惠券，不接收他人会员 ID |
| `/app-api/member/benefit/expiry-subscription` | GET/PUT | 读取渠道可用状态与本人授权；保存 `{smsEnabled? , wechatAccepted?, templateId?}`，微信单次授权须匹配当前模板 |
| `/admin-api/member/gift/expiry-notice-config` | GET | 只读渠道启用状态；部署环境配置启用后还需顾客主动订阅 |
| `/admin-api/member/gift/expiry-notice-log` | GET | 分页查询通知处理记录，短信日志 ID 可用于追踪原短信日志 |
| `/admin-api/member/gift/benefit/drink/save` | POST | 新增或编辑赠饮权益 `{id?, name, content, drinkProductId, status, sort}`；仅商品匹配的会员堂食订单可核销 |
| `/admin-api/member/benefit/log` | GET | 权益记录 |
| `/admin-api/member/tag/set` | POST | 打标签 |
| `/admin-api/member/gift/consumption/page` | GET | `memberId + pageNo/pageSize`；按已结账堂食订单展示结账金额、出杯数、优惠快照与关联权益流水，需 `member:gift:query` 权限 |
| `/app-api/staff/member/consumption/page` | GET | `memberCode + pageNo/pageSize`；员工识别会员后查看消费记录 |
| `/app-api/member/benefit/consumption/page` | GET | `pageNo/pageSize`；仅查询当前登录会员，不接收他人会员 ID |

到期提醒：Quartz 任务 `MemberGiftExpireJob` 保留 7/3/1/0 天促销权益内部提醒；`MemberExpiryNoticeJob` 每小时扫描 7/3/当天的权益和优惠券，对员工广播优惠券提示，并按已启用渠道与顾客授权提交对客通知。后台与员工端支持快照补查，平板按当前桌台订单会员查询到期券。短信与微信默认关闭，真实发送尚需渠道、模板和顾客授权联调，详见《会员到期通知接入.md》。

## 五、统计与薪酬（阶段5）

| 接口 | 方法 | 说明 |
|------|------|------|
| `/admin-api/stats/sales/weekly` | GET | 周销量（本周/上周/环比） |
| `/admin-api/stats/sales/monthly` | GET | 月度销量/销售额/毛利 |
| `/admin-api/stats/product/rank` | GET | 单品畅销/滞销榜 |
| `/admin-api/stats/table` | GET | 桌台：消费金额/出杯数/高峰时段 |
| `/admin-api/stats/server` | GET | 服务员：引导下单/会员绑定/核销数 |
| `/admin-api/stats/sales/export` | GET | Excel 导出（日期/品类/单品/桌号/服务员筛选） |
| `/admin-api/stats/salary/cups` | GET | 主调出杯统计（阶梯奖：200 基础 + 15杯+100 / 30杯+200 / 50杯+300，月封顶 5000，阈值可配置） |
| `/admin-api/stats/salary/server` | GET | 服务员提成统计 |
| `/admin-api/stats/salary/export` | GET | 三张薪酬报表导出 |

## 六、WebSocket 消息协议（阶段2）

路径 `/infra/ws`（基座 starter），业务消息统一信封：

```json
{ "type": "table-sync", "traceId": "...", "data": { ... } }
```

| type | 触发 | data | 订阅端 |
|------|------|------|--------|
| `table-sync` | 桌台状态变更 | `{version, tableId, tableCode, status, orderId, openedTime}` | 同门店、已授权的平板端/服务员端/管理端 |
| `order-sync` | 订单创建/加单/状态推进 | `{version, orderId, tableCode, orderState, items[], specialRemarks[], isTimeout}` | 同门店、已授权的平板端/服务员端 |
| `voucher-sync` | 核销完成/取消 | `{version, voucherCodeMasked, platform, amount, tableCode}` | 同门店、已授权的平板端/管理端 |
| `gift-expire` | 促销权益额度即将到期 | `{memberId, amount, expireTime, days}`，`days=0` 为当天 | 服务员端（弹窗）/管理端；平板卡片由桌台快照展示 |
| `coupon-expire` | 会员已领取优惠券即将到期 | `{memberId, amount, expireTime, days}`，不包含券兑换码 | 服务员端/管理端；平板优惠券卡片由桌台快照展示 |

特殊备注（少冰/无酒精/过敏）作为 `items[].specialRemarks` 随 order-sync 推送，平板端醒目渲染；超时规则：下单后 N 分钟未出品（N 可配置，默认 15 分钟），由 Quartz 任务标记 `isTimeout` 并推送。

连接建立时按门店和终端类型鉴权；事件只推送必要字段，券码、手机号等敏感信息不进入广播。断线重连后，客户端用最近版本号请求快照；版本不连续时丢弃增量并全量重拉。

## 2026-11-11 整桌制作兼容新增接口

以下均使用调酒师个人员工登录态，要求出品与查看全部订单权限，并校验店铺范围；设备令牌不能替代员工身份。原确认、单项出品、上桌及快照接口契约保留。

| 方法及实际路径 | 入参／结果 |
| --- | --- |
| GET `/app-api/staff/production/tables/{tableId}/context` | 返回服务端解析后的主桌、桌组、营业会话、订单版本、有效明细、待确认／待制作／制作中／待上桌量、`contextRevision` 与禁用原因；明细未知上桌量返回 null，不能当作已送达 |
| POST `/app-api/staff/production/tables/{tableId}/progress-bulk` | `action=START/READY`、`businessSessionId`、`contextRevision`、`requestId` 必填；持锁复算完整范围，全部成功或全部回滚；READY 只处理制作中商品，不自动确认加单和上桌 |
| GET `/app-api/staff/production/requests/{requestId}` | 仅原员工查询原成功结果；未查到返回 null，不代表在途请求失败，仍须沿用原编号和原内容重试 |

成功结果包含原请求编号、动作、主桌／营业会话、员工、完成时间、本次数量及订单／明细分解。相同员工及内容重试返回原结果，结账或清台后也不重做；身份或内容复用编号拒绝。范围／状态冲突返回 409 并保证本次未写入；超时、服务异常结果待核实，不生成新编号补做。全部份数不等于薪酬杯数。

详细业务范围与发布验证见 [整桌操作方案](./出品屏整桌操作简化方案-20261111.md)。

## 七、平板出品屏接口（阶段6，`/admin-api/tablet/*`）

| 接口 | 方法 | 说明 |
|------|------|------|
| `/admin-api/tablet/login` | POST | 平板设备登录（设备码+店长生成的一次性配对码，长期 token） |
| `/admin-api/tablet/overview` | GET | 全量桌台状态快照（首屏） |
| `/admin-api/tablet/order-detail?tableId=` | GET | 桌台订单详情：已点清单/出杯进度/成品图/配料/调制过程/特殊备注/验券状态 |
| WebSocket | — | 增量推送（见第六节），断线重连后调 overview 全量补齐 |

### 商品分类层级查询补充（2026-10-20）

新增 `GET /admin-api/product/catalog/category-page`，沿用商品分页查询参数和 `shop:store-product:query` 权限。选择一级 `cateId` 时包含自身及同门店二级分类商品，选择二级时仅查自身；返回原商品展示字段并带 `cateId`，供后台显示完整分类路径。保留原商品分页、分类 CRUD、顾客端 `/app-api/product/products` 的契约和行为。顾客端利用原响应的 `parentId` 分组，不改 API 封装；服务员端不受影响。

### 平板与明细制作补充（2026-10-20）

新增 `/app-api/staff/production/orders/{id}` 查询，以及其下 `/progress`、`/state`、`/item-op`、`/drink-benefit/redeem` 写接口；新增 `/admin-api/product/preparation/{id}` 查询和 `/admin-api/product/preparation` 保存出品资料。原整单接口和跨模块 API 契约保留。明细制作使用独立权限 `order:dine-order:production`。

平板快照保留原字段，补充 `generatedAt`、`timeoutMinutes`、商品 `making/ready/processSteps` 以及验券流水 `action`。WebSocket 新增设备鉴权 `ping/pong`，客户端收到刷新通知后串行取完整快照。详细请求字段、权限及兼容边界见 [平板出品屏实施与验收](./平板出品屏实施与验收.md)。

### 员工订单权限修复补充（2026-10-21）

新增 `GET /app-api/staff/dine-order/permissions`，需登录及 `order:dine-order:query`，返回布尔字段 create、operate、settle、production，供员工端显示可用操作。

旧员工端点保留 URL、请求和返回字段，补以下权限与订单/桌台所属门店校验：下单及加单（含会员版本）需要 `order:dine-order:create`；绑定会员、改单和赠饮核销需要 operate；查询、工作台和应收预览需要 query；确认线下到账及读取收款码需要 settle。旧整单状态推进需要 operate，目标为制作中/已出品时还需 production。新增 `TableLookupApi` 仅供模块间查询桌台归属，不修改已有跨模块 API 签名。

后台与顾客端原调用不变；员工新增权限脚本与验收结果见 `docs/审查报告/第一批修复影响范围与验收-20261021.md`。


### 整桌账单查询补充（2026-10-21）

新增三条只读业务接口，原快照、下单与支付接口保持原契约：

| 路径（GET） | 鉴权 |
|---|---|
| `/app-api/dine-order/table-bill?tableId=&tableSessionToken=` | 当前桌台有效令牌，无需会员登录 |
| `/app-api/staff/dine-order/table/{tableId}/bill` | 员工登录 + `order:dine-order:query` + 门店范围 |
| `/admin-api/tablet/table-bill?tableId=` | `X-Tablet-Token` 独立设备凭证 + 设备门店范围 |

三者返回统一账单：tableId、tableCode、orders、quantity（份）、originalAmount、discountAmount、paidAmount、unpaidAmount、onlinePendingAmount。线上待确认是待付的子集。orders 保留每次下单的 orderNo（字符串）、state、paid、onlinePending、createTime、脱敏 remark、金额和全部有效 items；items 只提供商品展示字段，不包含会员身份、成本和原始购物车 JSON。

仅查询当前营业会话，排除取消/整单退单和零数量明细，保留赠饮与部分已付。新增内部 `TableBillApi`、`TableBillContextApi`，不改已有跨模块 DTO；无表结构变化。范围、金额快照与发布验收见 `docs/审查报告/第二批整桌账单方案与验收-20261021.md`。


### 员工持久呼叫与掉线恢复补充（2026-10-21）

新增 GET `/app-api/staff/payment-assistance`：员工身份 + query 权限 + 本门店范围，返回未付、待结账、offline 堂食订单对应的持久呼叫。字段为 id、orderId、字符串 orderNo、tableId、tableCode、triggerTime、claimed、claimedByMe、payableAmount，不返回原始提醒文案或会员信息。

新增 POST `/app-api/staff/payment-assistance/{id}/claim`：员工身份 + operate 权限，门店/订单/提醒校验后记录接待人和时间，同人重试幂等，不同人冲突。接待不确认收款、不改变订单金额；已付、取消或转线上时拒绝旧状态。原顾客支付与运营提醒接口不变。

新增内部 `PaymentAssistanceReminderApi`，复用既有提醒表，无表结构变更。工作台与详情使用服务端快照、raw ping/pong 心跳、重连和定期补拉。发布前置条件与实测范围见 `docs/审查报告/第四批服务员掉线恢复与呼叫待办验收-20261021.md`。

### 验券对账筛选与全量导出补充（2026-10-21）

新增两条只读接口，后台对账页使用新接口；原 `/voucher/page`、`/voucher/export`、`/voucher/stats` 及验券、撤销、导入接口保留。

| 路径（GET） | 权限 | 返回 |
|---|---|---|
| `/admin-api/voucher/reconciliation/page` | 员工登录 + `voucher:query` | list、total、summary |
| `/admin-api/voucher/reconciliation/export` | 员工登录 + `voucher:export` | 全部匹配流水的 XLSX，文件名“验券对账.xlsx” |

共用可选参数：platform（douyin/dianping/meituan/other）、operatorId（本次流水操作员工）、tableCode（去首尾空格后精确匹配）、action（1～5）、startTime/endTime（`yyyy-MM-dd HH:mm:ss`，按流水创建时间，包含边界）。分页支持 pageNo/pageSize；导出不按分页截断。平台、券码和券信息来自当前主档；桌号优先本次营业会话快照，回退当前订单或当前券主档时返回 tableSource。客户端不可指定门店，绑定门店员工仅查询所属门店；无门店绑定账号沿用全局管理范围，仍受权限和现有租户拦截规则约束。

list 提供 voucherCodeMasked，不返回原始 voucherCode；Excel 由独立导出权限保护，包含完整券码、字符串业务订单号、流水状态、操作人、原因和关联缺失说明。createTime 沿用项目时间戳序列化，页面使用 dateFormatter。summary 按全部匹配流水分别累计待核对登记、核销流水、撤销流水，不作为平台确认收款或订单净抵扣额。本地 platformRequestId 仅作请求追踪；当前无独立平台回执，结果和 Excel 明确提示“未留存平台核销凭证”。验收证据与限制见 `docs/审查报告/第五批验券对账筛选与全量导出验收-20261021.md`。

### 营业时间与营业日分界（2026-10-21）

新增 GET `/admin-api/store/business-schedule?shopId=` 和 PUT `/admin-api/store/business-schedule`，员工登录 + `store:shop:update` 权限，绑定门店员工不能查询或修改其他门店。GET 返回原运营设置的可编辑字段以及 `businessDayStart`（默认 `06:00`）；PUT 接收这些字段，营业开始/结束与分界均为严格 `HH:mm`，门店 ID 必须大于 0，开始和结束不能相同，允许结束早于开始表示次日结束。营业时间与分界在同一事务保存，失败整体回滚。

后台“运营设置”和“系统设置→基础配置”使用新增方法 `getBusinessSchedule/saveBusinessSchedule`；原 `/store/operation-setting` GET/PUT、原 API 封装 `get/save`、通知设置入口和 `StoreOperationSettingApi` 保留。原设置的营业时间仍读写同一运营配置表；新分界独立存储，旧请求不含它也不会覆盖。客户端、服务员和平板无需增加输入字段。

新增内部 `StoreBusinessDayApi.getRule(shopId)`，返回 `BusinessDayRule`，包含 `dateOf(LocalDateTime)` 和 `startsAt(LocalDate)`，使用门店应用本地时间。原报表与定时薪酬任务尚未接入，当前保存不触发历史重算，不改变支付或自动限制营业时间外下单。

### 新经营报表与出品薪酬试算（2026-10-21，第七批）

> 第八批实施后：后台薪酬已改用下节独立工时工资接口，原接口保留旧版兼容，不能用作最终新版工资。

> 后续更正：本节工资接口仍为旧版固定晚薪/封顶规则。用户最终确认改为管理员确认工时×时薪、零杯计薪、30/60/100杯最高档奖金、无封顶，同时新增永久归属/个人复购及人工社媒奖励。第八批工资新接口已实施，归属/社媒尚未实施；调用影响和新增兼容方案见[最终执行口径与影响范围](./15-最终执行口径与影响范围-20261021.md)。

以下新增接口供四个后台既有页面使用；上一节“尚未接入”属于第六批历史状态，新接口现已使用营业日规则。原 `/order/analysis/*`、原 API 封装、旧薪酬任务和旧统计表继续保留。

| 新路径（GET，前缀 `/admin-api/order/reporting`） | 权限（均另需员工登录与门店范围） | 返回 |
|---|---|---|
| `/sales` | `order:analysis:query` | 实际营业日范围、dayStart、明细lines、summary、products、tables、servers、previousProducts、excludedUnknownCategoryLines |
| `/sales/export` | `order:analysis:export` | XLSX；view=detail/product/table/server，使用与查询相同计算 |
| `/salary` | `salary:report:query` | 实际区间、daily、monthly、unknownUnitQuantity、legacyQuantity |
| `/salary/export` | `salary:report:export` | XLSX；view=daily/monthly，试算结果而非发薪凭证 |

参数：shopId（绑定门店员工可省略且不能改成其他店；全局账号必须指定正数门店ID）、startDate/endDate（`yyyy-MM-dd`，成对填写、包含两个营业日、最多366天）、period（range/week/month，默认range）。空日期分别取最近30个营业日/本周/本月；明确日期优先，不再忽略月中起点。经营查询另支持 productId、categoryId、tableId、serverId；薪酬仅支持门店和营业日，收到其他筛选拒绝而不静默忽略。

经营范围为已结账、已支付、退款状态为空或0、未删除的堂食订单；非零退款状态订单不纳入，尚不提供退款流水净额核算。按下单时间落入当前门店分界组成的半开区间。实收优先 payable_amount，缺失时回退 pay_price 并标识；整单先按全部正数量明细的销售单价×数量分摊，再筛商品，使用稳定分币尾差分配。缺成本则 costAmount/grossProfit 为 null，不当作0。品类来自销售快照，缺失导致无法归属筛选时返回警示数量；在售零销量商品按当前目录补零。服务员引导金额归订单 server_id，实际绑定次数归匹配订单的 BIND_MEMBER 日志 operator_id，不使用消费会员去重数替代绑定事件。响应不返回原始会员ID。

薪酬使用出品事件里已保存的营业日，只对单位“杯”计杯，按门店/员工/月封顶5000元；每个有杯数的营业晚基础200元，15/30/50杯分别加100/200/300元，100杯不另加档，阶梯取最高档。区间从月中开始时，先计算此前营业晚占用的封顶额度。缺单位事件和历史/拆分后无法关联的已出品明细分别提示待核对，不按旧 makerId 推断全部杯数。查询与导出权限独立。

新增内部商品 API `ProductAccountingApi`，供新明细保存销售规格成本/品类/单位；原下单、加单、赠饮、换酒、分桌、旧整单 READY 和新明细 READY 的请求/返回契约不变，按已确认影响范围补事务内事实写入。顾客、服务员和平板 API 封装无需修改。详见第七批验收报告。


### 管理员出勤与工时工资（2026-10-21，第八批）

统一前缀`/admin-api/order/work-payroll`，全部需已登录员工、租户与门店范围检查。没有新增员工打卡、定位接口。原reporting工资端点及其API封装保留，新页面切换新增workPayroll API。

| 方法/路径 | 权限 | 作用 |
|---|---|---|
| GET /policy | salary:report:query | 查询门店新版规则生效时间；不存在表示未启用 |
| POST /activate?shopId= | salary:attendance:manage | 首次记录当前服务端生效时间，重复不改时间，不回算历史 |
| GET/POST /rates | salary:attendance:manage | 查时薪历史/新增生效时薪，不覆写旧记录 |
| GET /attendance | salary:attendance:manage | 按门店及营业日查询重叠区间的出勤记录 |
| POST /attendance | salary:attendance:manage | 新增/修改实际已完成出勤，保存待确认、时薪快照和原因；修改带expectedVersion |
| POST /attendance/{id}/confirm | salary:attendance:manage | 按shopId与expectedVersion确认出勤；重复确认不多记审计 |
| GET /attendance/{id}/history?shopId= | salary:attendance:manage | 出勤前后快照、原因与操作人 |
| GET /report | salary:report:query | 固定06:00，零杯计确认工时，30/60/100杯最高档100/200/300元，无月封顶 |
| GET /export | salary:report:export | 与report相同计算，view=daily/monthly，XLSX非发薪凭证 |

report/export沿用ReportQueryVO的门店和营业日期（最多366日），拒绝商品/桌台/服务员筛选。返回shopId、enabled、effectiveFrom、daily/monthly及未知单位/旧分界事件提示。行含workDays、workedHours、cupCount、knownBaseAmount、baseAmount、tierAmount、totalAmount、pendingRecords、missingAttendanceDays。基础工资或工时缺失时baseAmount/totalAmount为null，不显示成0；月汇总只覆盖查询区间，不冒充整月。

时薪入参shopId、employeeId、hourlyRate、effectiveFrom（yyyy-MM-dd HH:mm:ss）；出勤入参id可选、shopId、employeeId、startTime、endTime、expectedVersion、reason。只允许新版启用后的实际已完成班次；有效时薪按startTime匹配，确认前不计入基础工资。跨06:00按实际秒数拆分，各营业日汇总后金额四舍五入两位，月汇总累加日金额，不扣休息、不自动重算历史。新管理权限只登记菜单、不自动授予岗位。


### 永久客户归属与个人复购（2026-10-21，第九批）

以下均为新增接口，不改变原认证、下单、订单会员识别和实际服务员工接口的请求响应。查询和导出不与原服务员实际服务统计混名。

| 路径 | 权限/身份 | 行为 |
|---|---|---|
| POST /app-api/staff/customer-attribution/invitation | 员工登录、customer:attribution:invite、本店范围 | 生成本人10分钟一次性引导码；shopId绑定门店可省略，全局员工须指定 |
| POST /app-api/staff/customer-attribution/code | 同上，且码属于本人、未用、未过期 | token换微信小程序码，scene=i=token，落地pages-user/attribution/index；真实平台凭证待配置 |
| GET /app-api/customer-attribution/mine | 顾客本人登录 | 仅返回本人归属展示，不提供他人会员ID查询 |
| POST /app-api/customer-attribution/preview | 顾客本人登录，token | 预览员工姓名/到期时间，不创建绑定 |
| POST /app-api/customer-attribution/bind | 顾客本人登录，token | 本人明确确认后首绑；历史paid=1且实收大于0消费拒绝，未知/异常金额待核对；零元单不阻止首绑，唯一归属防抢绑 |
| GET /admin-api/order/customer-attribution/report | 员工登录、customer:attribution:query、门店范围 | 门店/营业日/employeeId，返回employees汇总和lines明细 |
| GET /admin-api/order/customer-attribution/export | 员工登录、customer:attribution:export、门店范围 | 相同条件，view=summary/detail，全量匹配XLSX |

引导码仅接受20位随机URL安全字符，不接受客户端指定员工ID；数据库保存SHA256摘要。绑定关系同租户会员唯一，跨店消费仍保留原员工，查询按订单门店隔离，新客计数按首绑门店。返回顾客代号不暴露原始会员ID/手机号。

新订单同步保存归属快照；分桌继承原归属及下单营业日，不因操作跨06:00被当作复购。有效业绩只纳入归属快照对应的当前已付、已结账且实收大于0的堂食订单，排除取消、删除及非零退款状态；零元单不计消费/复购，也不阻止新客首绑，实际出杯仍按出品事件计薪。缺实收金额保留待核对明细，不计入已确认消费/复购人数和订单数，金额汇总标未知并另列已知小计。首绑当晚重复下单不计跨日复购，后续任何营业日消费按原员工统计；订单按原始下单营业日划分，付款后才计入，不按付款时刻跨日。历史付款判定包含已删除/退款旧订单，不能据此重新认领为新客；未知或负数历史金额不推断为零元；不回填绑定前订单或匿名订单。

日期复用ReportQueryVO的成对起止营业日、最多366日，默认最近30日；新增employeeId为归属员工，拒绝商品/品类/桌台/serverId筛选。汇总含新客数、消费人数/订单数/金额、复购人数/订单数/金额、未知金额数；订单数包含分桌订单，人数按归属顾客去重。查询与导出分权，新增权限脚本只登记菜单，不自动授权。

时间协议修正：本批引导码到期时间和第八批出勤/时薪新增字段显式使用局部LocalDateTime序列化/反序列化器，保持文档约定的yyyy-MM-dd HH:mm:ss字符串，避免被项目全局时间戳规则误解析为1970；未修改全局时间协议或存量其他接口。


### 社媒活动与人工审核奖励（2026-10-21，第十批）

全部新增端点，需员工认证、租户与门店校验，不更改原工资、社媒登录或文件上传端点。文件保存只调用现有infra-api FileApi。

| 方法与路径 | 权限 | 行为 |
|---|---|---|
| GET /admin-api/order/social-reward/activities | social:reward:activity | 本店全部活动 |
| POST /admin-api/order/social-reward/activities | social:reward:activity | 新建/修改；已有活动需expectedVersion |
| GET /admin-api/order/social-reward/report | social:reward:query | 汇总和提交明细，不含文件URL |
| GET /admin-api/order/social-reward/submissions/{id} | social:reward:query | 本店证据、提交要求与审核记录 |
| POST /admin-api/order/social-reward/submissions/{id}/review | social:reward:review | approved、reason、shopId；不能审核自己，驳回必填原因，同结论重试幂等，不能覆盖终态 |
| GET /admin-api/order/social-reward/export | social:reward:export | 同查询条件，view=summary/detail，XLSX不含URL/摘要 |
| GET /app-api/staff/social-reward/activities | social:reward:submit | 当前营业日开放活动 |
| POST /app-api/staff/social-reward/evidence | social:reward:submit | multipart file，PNG/JPEG≤5MB，校验内容/尺寸，返回本人证据ID与URL |
| POST /app-api/staff/social-reward/submissions | social:reward:submit | activityId、evidenceId、note；员工身份和金额由服务端确定 |
| GET /app-api/staff/social-reward/submissions | social:reward:submit | 本人提交，默认最近30营业日 |
| GET /app-api/staff/social-reward/submissions/{id} | social:reward:submit | 本人证据，不能查看同事提交 |

门店绑定账号可省shopId，全局账号必须指定；当前员工页面使用绑定门店账号。活动入参title/requirements/rewardAmount/startDate/endDate/enabled；日期为yyyy-MM-dd营业日，包含起止日，金额0.01～999999.99元为数据库精度边界。无删除活动或审核后改单端点。

Query起止日期成对、最多366日，默认最近30营业日，只支持shopId、employeeId、activityId、status(0待审核/1通过/2驳回)；拒绝商品/品类/桌台/serverId，员工不能指定他人employeeId。按提交营业日统计，06:00切分，不按审核日或截图猜发布日期。

同员工同活动每营业日最多一次奖励；待审核占名额，驳回可重提且保留原记录。同活动待审核/已通过的同摘要图片不可再次提交；编辑截图或跨活动复用仍由管理员人工核验，不声称自动识别社媒真实性。活动行锁串行名额、金额快照、改价与审核；通过后按提交时金额汇总，不写工时工资，不自动付款。停用活动不撤销历史提交，也不阻止旧提交审核。5项新权限只登记、不自动授权。

### 服务员个人工作台补齐（2026-10-21）

全部为新增只读端点，要求员工身份及 `order:dine-order:query` 权限；员工 ID 从登录态取得，不接受指定其他员工。绑定门店账号同时限制本店订单；沿用租户与数据权限机制。

| 方法与路径 | 行为 |
|---|---|
| GET /app-api/staff/workbench/summary | 返回 businessDate、todayOrderCount、pendingOrderCount、settledOrderCount |
| GET /app-api/staff/workbench/orders | view=TODAY/PENDING/SETTLED，默认 TODAY；pageNo≥1，pageSize=1～100，默认10；返回 list、total |
| GET /app-api/staff/workbench/orders/{id} | 仅本人代客订单；返回原员工快照字段及 order 概要，已结账订单清台后仍按订单 ID 查询 |

TODAY 按北京时间营业日 `[当日06:00, 次日06:00)` 筛选创建时间，凌晨归前一营业日；PENDING 包含全部历史状态 10/20/30/40/50/60；SETTLED 包含全部历史状态70。三种视图均限制 `serverId=当前员工`、`dineType=1`，排除逻辑删除订单。TODAY 包含当天取消/退单；取消/退单不属于 PENDING/SETTLED。列表按创建时间、ID倒序稳定排序，逐页读取期间新增或状态变化可通过刷新重读。

order 概要包含 orderId、orderNo、tableId、tableCode、orderState、createTime、payableAmount；createTime 明确为 `yyyy-MM-dd HH:mm:ss` 字符串，businessDate 为 `yyyy-MM-dd`。已付或线上支付中优先返回锁定应付金额；历史已付订单缺快照时使用原 payPrice，未付订单使用现有堂食应收计算。只返回必要业务字段，不返回会员身份、手机号或完整订单 DO。

原 `/staff/dine-order/summary` 及原各端 API 封装保留，不修改既有契约。新增接口仅服务员端调用，后台和顾客端不需调整，无数据库结构变更。第三方券平台适配仍为待核对占位，本批未实现真实平台核销，也不把登记金额作为订单抵扣。


## 2026-10-22 新增：本桌账单结算（原单笔接口保留）

顾客端 `/app-api/dine-order/table-checkout`：

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/preview` | 桌台凭证鉴权后返回账单、订单版本与金额摘要、结账条件、进行中结算 |
| POST | `/offline` | 提交预览摘要和幂等请求号，冻结整桌订单并呼叫服务员 |
| POST | `/online` | 冻结整桌金额，以 `TB` 前缀结算号发起一笔商户交易 |
| POST | `/reconcile` | 按结算号核对付款；清台后原付款凭证仍只能查本结算单 |
| POST | `/switch-offline` | 查单、关单并再次确认后转线下；未知结果不转线下 |
| POST | `/cancel-offline` | 尚未确认收款的线下结算撤销并恢复点单 |

顾客请求均带 `tableId`、`tableSessionToken`；创建结算另带 `snapshot`、`requestId`；支付另带 `payType`、`platform` 及小程序 `wxCode`；查询/撤销带 `settlementNo`。

员工端新增 `/app-api/staff/dine-order/table/{tableId}/checkout/preview`（GET）与 `/confirm-offline`（POST），要求结账权限及门店资源校验。确认请求沿用 `requestId / expectedVersions` 结构。后台现有整桌确认接口兼容分流到新结算流程；原接口参数和返回结构保持。


## 2026-10-25 补充：堂食主订单 v2

下列相对路径按对应 app/admin 前缀调用，旧响应字段不改成批次含义。

| 方法 | 路径 | 作用 |
| --- | --- | --- |
| POST | `/app-api/dine-order/v2/submit` | 登录顾客提交；已有活动主单时追加批次 |
| POST | `/app-api/dine-order/v2/guest/submit` | 有效桌码免手机号提交，同样归入活动主单 |
| GET | `/app-api/dine-order/v2/table-bill` | 返回 `{ bill, batches }`；bill.orders 始终是真实主订单 |
| GET | `/app-api/dine-order/v2/table-checkout/preview` | 同一桌台锁内读取主单、批次、结账快照与付款状态 |
| POST | `/app-api/staff/dine-order/v2/submit`、`/submit-with-member` | 员工代客首次提交或追加 |
| POST | `/app-api/staff/dine-order/v2/add-items`、`/add-items-with-member` | 员工向现有主单加单，不能在原单结束后变成新消费 |
| POST | `/app-api/staff/offline-order/v2/submit` | 员工离线队列补交，仅核对本次批次的金额及明细 |
| GET | `/app-api/staff/dine-order/v2/table/{tableId}/bill` | 员工读取主单及批次 |
| POST | `/app-api/staff/dine-order/v2/{orderId}/batch/{batchId}/state` | 确认、上桌或取消指定批次，校验主单版本 |
| POST | `/app-api/staff/dine-order/v2/{orderId}/batch/{batchId}/bind-member` | 仅为所选未结账批次绑定经服务端验证的会员 |
| GET | `/admin-api/dine-order/manage/v2/{id}` | 后台主单详情附带独立批次列表 |
| GET | `/admin-api/tablet/v2/table-bill` | 配对设备读取本店主单及批次 |

提交结果为 `{ orderId, batchId, batchNo }`：orderId 是稳定业务主订单号，batchId 是本次点单批次内部标识；batchNo=0 表示首次下单。整桌结账继续使用现有结算单、主单版本和金额快照；旧支付查单/回调保留，新线上支付仍关闭。

员工离线草稿增加客户端 `orderModel:2` 选择 v2 发送入口；原有未交草稿继续使用旧入口及原请求编号。新模型会话拒绝旧提交，不自动将旧草稿重定向为新批次。

后台新增 `POST /admin-api/dine-order/manage/v2/{id}/batch/{batchId}/state`，允许有查询全部订单及操作权限的管理员确认、上桌或取消指定批次。v2 批次结果另含原始 `submittedItems`；不得把该历史快照再加入当前商品合计。


## 2026-10-25：会员资料与可选赠送抵扣

以下均按单店业务处理，不新增线上支付入口：

| 端 | 方法与路径 | 契约 |
| --- | --- | --- |
| 顾客 | PUT `/app-api/member/profile` | 登录会员主动修改 nickname/avatar/birthday/gender；均可不传，空值不覆盖已有资料，不接受手机号或身份字段 |
| 顾客 | POST `/app-api/member/profile/bind-mobile` | 当前登录态 + mobile/code；使用短信场景 2 验证；其他会员占用时拒绝，不自动合并 |
| 顾客 | POST `/app-api/member/profile/bind-wechat` | 当前登录态 + 新鲜微信 code；服务端换取身份；禁止覆盖其他会员绑定 |
| 顾客 | POST `/app-api/dine-order/v2/benefit-preview` | 原点单参数 + 必填 useGift 布尔值；校验桌台、商品、会员和优惠券，服务端计算折扣、券、可用额度、预计抵扣及应付；不扣权益或库存 |
| 顾客 | POST `/app-api/dine-order/v2/submit-with-benefits` | 同上，按 useGift 决定是否抵扣；身份取服务端登录态，不接收客户端抵扣金额；请求编号不能变更抵扣选择后复用 |
| 后台 | POST `/admin-api/member/gift/create` | 新增可选 requestId；更新后的后台每次登记生成，失败重试沿用；同键不同内容拒绝。金额最多两位小数 |

保留旧资料保存与点单端点。旧 `/member/user/update-nickname` 禁止借 mobile 字段修改手机号；旧 `/member/user/update-mobile` 校验原手机号与当前登录会员一致。新顾客资料页仅调用新资料端点。服务员与平板继续按现有会员识别、批次及整桌账单端点工作；没有改动它们的请求契约。折扣、优惠券、促销抵扣结果通过现有批次/订单金额汇总至线下整桌应收。

促销额度无额外门槛，适用于本次堂食商品，可与会员折扣和优惠券叠加，最多抵至零。顾客默认不勾选；勾选后按临近到期优先消耗。取消只按原来源和原期限返还，过期部分不重新变为可用额度。

## 2026-10-26 会员经营及线下兑礼

管理端新增 `/member/operation/{page,get,submit,history,points,points/revoke}` 和 `/score/offline/{gifts,gift/save,redeem,page,deliver,cancel,return}`；顾客新增本人 `/member/benefit/{operation,points}` 与 `/score/offline/{gifts,history}` 只读接口。开通、兑礼、冲正、礼品维护分别授权；原资料接口不再允许改变积分与等级；旧线上积分订单 submit 拒绝新兑换，历史读取保留。详见实施影响报告。


## 2026-10-27 赠送积分期限与权益弹窗

| 接口 | 权限与行为 |
| --- | --- |
| GET /app-api/member/benefit/expiry-overview | 登录会员本人；返回 points（可用积分）、pendingPoints（待补期限）和 items；items 合并有效促销金额、赠饮、会员折扣、优惠券及积分批次，按到期时间升序；不会返回其他会员积分或管理员补录审计 |
| POST /admin-api/member/operation/points/prepare-history?memberId= | 仅 super_admin；无历史来源时按原余额生成期初来源，暂不激活积分；有来源时仅核对总账，不重复生成 |
| POST /admin-api/member/operation/points/expiry | 仅 super_admin；memberId、grantId、expireTime、reason 必填，逐笔补录未来期限并记录管理员审计；相同管理员、原因与期限重试幂等，不能覆盖已经设置的期限 |

原 POST /admin-api/member/operation/submit 请求增加 pointsExpireTime：points 大于零时必须为未来时间，积分为零时不要求。原请求重试保留原编号与内容，支持缺失新增空字段的历史请求核对。会员经营 get/page 的 points 改为实时有效积分，增加 pendingPoints；积分流水增加 expireTime、expiryOperatorId、expiryReason、expirySetTime。线下兑礼接口路径和参数不变，服务端排除过期及待补期限积分，优先扣最近到期来源；撤销不延长原期限。


## 2026-10-27 补充：统一标签库与独立经营操作

| 方法 | 管理端路径（省略 /admin-api） | 用途／权限 |
| --- | --- | --- |
| GET | /member/tag-catalog/list | 标签定义（含停用项），member:tag:query |
| POST | /member/tag-catalog/save | 新建／修改名称、范围和启用状态，携带 version；member:tag:manage 且 super_admin／manager |
| GET | /member/tag-catalog/member?memberId=… | 一致读取会员标签定义 ID 与资格 version，member:tag:query |
| POST | /member/tag-catalog/bind | memberId、tagIds、tagVersions、version、requestId；member:tag:set 且 super_admin／manager；幂等、并发校验及审计 |
| POST | /member/operation/submit-v2 | 与原经营请求一致，tags/publicTags 必须为空；完全不修改标签，member:operation:create |

原 `/member/gift/tag/set` 对新写入返回明确的升级提示；原经营 `/submit` 优先核对历史幂等记录，未执行的新请求仅允许携带与当前标签一致的快照，不再写标签。原读取格式与顾客可见范围保留。待核对旧请求沿用原内容和原端点，不能改包重发。
