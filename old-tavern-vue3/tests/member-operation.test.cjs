const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, watch, reactive } = require('vue')
const { parse } = require('vue/compiler-sfc')
const ts = require('typescript')
function panel(api = {}, points = false, storage = new Map()) {
  const file = path.resolve(__dirname, points ? '../src/views/mall/member/points/index.vue' : '../src/views/mall/member/user/MemberOperationPanel.vue')
  const source = parse(fs.readFileSync(file, 'utf8')).descriptor.scriptSetup.content.replace(/^import .*$/gm, '')
  const warnings = [], requests = []
  const member = { memberId: 1, version: 0, levelId: 2, levelName: 'VIP', discount: 0.9, points: 100, internalTags: [], publicTags: [], tags: [] }
  const context = { ref, watch, reactive, defineOptions() {}, onBeforeRouteLeave() {}, onMounted() {}, useRoute: () => ({ query: {} }), useRouter: () => ({ replace: async () => {} }), crypto: require('node:crypto').webcrypto, useUserStore: () => ({ getUser: { id: 9 } }),
    sessionStorage: { setItem: (key, value) => storage.set(key, value), getItem: key => storage.get(key) },
    dayjs: require('dayjs'), useMessage: () => ({ confirm: async () => {}, success() {}, warning: msg => warnings.push(msg) }), defineExpose() {}, defineEmits: () => () => {},
    getLevelList: async () => [{ id: 2, name: 'VIP', discount: 0.9 }], getBenefitConfigs: async () => [], getMemberOwner: async () => ({ bound: true, employeeName: '员工甲' }),
    Api: { getOperationMember: async () => member, submitOperation: async data => { requests.push(data); return 1 },
      getPointLogs: async () => ({ list: [], total: 0 }), getOfflineGifts: async () => ({ list: [], total: 0 }), getRedemptions: async () => ({ list: [], total: 0 }), ...api, submitIndependentOperation: api.submitIndependentOperation || api.submitOperation || (async data => { requests.push(data); return 1 }) } }
  const exports = points ? '{open:selectMember,redeem,redeemPending,selectedGift,quantity,memberConfirmed,canSwitch,busy,member,pointLogs,redemptions,openPointExpiry,pointExpiryTime,pointExpiryReason,pointExpiryPending,pointExpiryVisible,savePointExpiry,prepareHistory}' : '{open,form,submit,pending,close,busy,member,tab,giftKinds,attachBenefits,changeGiftKinds,toggleAttached,pendingEndpoint,openRefund,refundForm,refundMax,ownerText}'
  const script = ts.transpileModule(source + '\nglobalThis.panel=' + exports, { compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS } }).outputText
  vm.runInNewContext(script, context)
  return { state: context.panel, storage, warnings, requests }
}
test('会员归属可见，退款默认只登记剩余金额且不自动撤销权益', async () => {
  const { state: s } = panel({ getRefundRemaining: async () => 149 })
  await s.open(1); assert.match(s.ownerText.value, /员工甲/)
  await s.openRefund({ id: 20, payload: '{}' })
  assert.equal(s.refundMax.value, 149); assert.equal(s.refundForm.value.amount, 149)
  assert.equal(s.refundForm.value.cancelQualification, false); assert.equal(s.refundForm.value.revokeUnused, false)
})
test('网络结果未知时保留同一开通请求和内容，重试不重复生成赠送', async () => {
  const calls = []; let fail = true
  const { state: s, storage } = panel({ submitOperation: async data => { calls.push(JSON.stringify(data)); if (fail) throw Error('断网'); return 1 } })
  await s.open(1); s.form.value.reason = '开通赠送'; s.form.value.points = 50; s.form.value.pointsExpireTime = '2099-01-01 00:00:00'
  await s.submit(); assert.ok(s.pending.value); assert.equal(storage.size, 1)
  s.form.value.points = 999
  fail = false; await s.submit()
  assert.equal(calls.length, 2); assert.equal(calls[0], calls[1]); assert.equal(s.pending.value, undefined)
})
test('服务端明确拒绝后可修改输入，未知网络结果则阻止关闭', async () => {
  const { state: s, warnings } = panel({ submitOperation: async () => { throw 'error' } })
  await s.open(1); s.form.value.reason = '开通'; await s.submit(); assert.equal(s.pending.value, undefined)
  s.pending.value = { requestId: 'unknown_request' }; let closed = false; s.close(() => { closed = true })
  assert.equal(closed, false); assert.ok(warnings.length)
})

test('赠送积分必须选择未来到期时间，无积分时不要求期限', async () => {
  const { state: s, requests, warnings } = panel()
  await s.open(1)
  s.form.value.reason = '人工赠送'
  s.form.value.points = 20
  await s.submit()
  assert.equal(requests.length, 0)
  assert.ok(warnings.some(text => text.includes('积分到期时间')))
  s.form.value.pointsExpireTime = '2000-01-01 00:00:00'
  await s.submit()
  assert.equal(requests.length, 0)
  s.form.value.pointsExpireTime = '2099-01-01 00:00:00'
  await s.submit()
  assert.equal(requests[0].pointsExpireTime, String(require('dayjs')('2099-01-01 00:00:00').valueOf()))
  s.form.value.reason = '无积分调整'
  s.form.value.points = 0
  await s.submit()
  assert.equal(requests.length, 2)
})

test('新请求的各到期时间发送毫秒时间戳，历史待核对请求保持原样', async () => {
  const calls = [], storage = new Map()
  let { state: s } = panel({ submitOperation: async data => calls.push(JSON.parse(JSON.stringify(data))) }, false, storage)
  await s.open(1)
  s.form.value.reason = '核对时间'
  s.form.value.expireTime = '2099-01-01 01:02:03'
  s.form.value.giftExpireTime = '2099-02-01 01:02:03'
  s.form.value.pointsExpireTime = '2099-03-01 01:02:03'
  s.form.value.drinkExpireTime = '2099-04-01 01:02:03'
  await s.submit()
  const dates = { expireTime: '2099-01-01 01:02:03', giftExpireTime: '2099-02-01 01:02:03', pointsExpireTime: '2099-03-01 01:02:03', drinkExpireTime: '2099-04-01 01:02:03' }
  for (const [key, value] of Object.entries(dates)) {
    assert.equal(calls[0][key], String(require('dayjs')(value).valueOf()))
  }
  const old = { ...calls[0], requestId: 'old_pending', pointsExpireTime: '2099-03-01 01:02:03' }
  storage.set('member-operation-pending-9-1', JSON.stringify({ pending: old }))
  ;({ state: s } = panel({ submitOperation: async data => calls.push(JSON.parse(JSON.stringify(data))) }, false, storage))
  await s.open(1); await s.submit()
  assert.deepEqual(calls[1], old)
})

test('历史期限补录逐笔确认，未知结果重试保持期限且阻止切换会员', async () => {
  const calls = []
  let fail = true
  const { state: s, warnings } = panel({ setPointExpiry: async data => {
    calls.push(JSON.stringify(data))
    if (fail) throw Error('断网')
  } }, true)
  await s.open(1)
  s.openPointExpiry({ id: 8, remaining: 50 })
  await s.savePointExpiry()
  assert.equal(calls.length, 0)
  assert.ok(warnings.length)
  s.pointExpiryTime.value = '2099-01-01 00:00:00'
  s.pointExpiryReason.value = '逐笔核对'
  await s.savePointExpiry()
  assert.equal(s.canSwitch(), false)
  s.pointExpiryTime.value = '2099-02-01 00:00:00'
  fail = false
  await s.savePointExpiry()
  assert.equal(calls[0], calls[1])
  assert.equal(s.pointExpiryVisible.value, false)
  assert.equal(s.canSwitch(), true)
})
test('线下兑礼须明确核实本人意愿，结果未知重试仍沿用原礼品数量', async () => {
  const calls = []; let fail = true
  const { state: s } = panel({ redeemGift: async data => { calls.push(JSON.stringify(data)); if (fail) throw Error('断网'); return 1 } }, true)
  await s.open(1); s.selectedGift.value = 8; s.quantity.value = 2
  await s.redeem(); assert.equal(calls.length, 0)
  s.memberConfirmed.value = true; await s.redeem(); assert.ok(s.redeemPending.value)
  s.quantity.value = 100; fail = false; await s.redeem()
  assert.equal(calls[0], calls[1]); assert.equal(s.redeemPending.value, undefined)
})


test('积分独立页面恢复未知兑换，阻止切换会员并保留经营待核对请求', async () => {
  const storage = new Map()
  const key = 'member-operation-pending-9-1'
  const original = { requestId: 'original_redeem', memberId: 1, productId: 8, quantity: 2, memberConfirmed: true }
  storage.set(key, JSON.stringify({ pending: { requestId: 'pending_grant' }, refundPending: { requestId: 'pending_refund' }, redeemPending: original }))
  const calls = []
  const { state: s } = panel({ redeemGift: async data => calls.push(JSON.parse(JSON.stringify(data))) }, true, storage)
  await s.open(1)
  assert.deepEqual(JSON.parse(JSON.stringify(s.redeemPending.value)), original)
  assert.equal(s.canSwitch(), false)
  await s.open(2)
  assert.equal(s.member.value.memberId, 1)
  await s.redeem()
  assert.deepEqual(calls, [original])
  assert.equal(s.canSwitch(), true)
  const saved = JSON.parse(storage.get(key))
  assert.equal(saved.pending.requestId, 'pending_grant')
  assert.equal(saved.refundPending.requestId, 'pending_refund')
  assert.equal(saved.redeemPending, undefined)
})

test('经营弹窗提交时不覆盖独立积分页面的未知兑换', async () => {
  const storage = new Map()
  const key = 'member-operation-pending-9-1'
  storage.set(key, JSON.stringify({ redeemPending: { requestId: 'unknown_redeem' } }))
  const { state: s } = panel({}, false, storage)
  await s.open(1)
  s.form.value.reason = '开通赠送'
  await s.submit()
  assert.equal(JSON.parse(storage.get(key)).redeemPending.requestId, 'unknown_redeem')
})

test('新经营操作走独立端点，不携带标签；旧待核对请求仍走原端点', async () => {
  const calls = []
  const storage = new Map()
  let { state: s } = panel({ submitIndependentOperation: async data => calls.push(['v2', data]), submitOperation: async data => calls.push(['legacy', data]) }, false, storage)
  await s.open(1); s.form.value.reason = '开通'; await s.submit()
  assert.equal(calls[0][0], 'v2'); assert.equal(calls[0][1].tags.length, 0)
  const original = { ...calls[0][1], requestId: 'legacy_pending', tags: ['原标签'] }
  storage.set('member-operation-pending-9-1', JSON.stringify({ pending: original }))
  ;({ state: s } = panel({ submitOperation: async data => calls.push(['legacy', data]) }, false, storage))
  await s.open(1); await s.submit()
  assert.equal(calls[1][0], 'legacy'); assert.equal(calls[1][1].requestId, 'legacy_pending'); assert.equal(calls[1][1].tags[0], '原标签')
})

test('取消附赠或某个赠送项目会清除对应发放数量', async () => {
  const { state: s } = panel()
  await s.open(1)
  s.form.value.points = 20; s.form.value.giftAmount = 30; s.form.value.drinkQuantity = 2
  s.giftKinds.value = ['points']; s.changeGiftKinds()
  assert.equal(s.form.value.points, 20); assert.equal(s.form.value.giftAmount, 0); assert.equal(s.form.value.drinkQuantity, 0)
  s.attachBenefits.value = false; s.toggleAttached(); assert.equal(s.form.value.points, 0)
})
