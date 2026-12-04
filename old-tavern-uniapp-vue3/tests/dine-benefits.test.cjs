const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), vm = require('node:vm'), path = require('node:path')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const ts = require('../../yshop-drink-vue3/node_modules/typescript')
function fixture() {
  const source = fs.readFileSync(path.resolve(__dirname, '../pages-checkout/dine/dine.vue'), 'utf8')
  let script = source.match(/<script setup>([\s\S]*?)<\/script>/)[1]
  const parsed = ts.createSourceFile('dine.js', script, ts.ScriptTarget.Latest, true, ts.ScriptKind.JS)
  for (const statement of [...parsed.statements].reverse()) {
    if (ts.isImportDeclaration(statement)) script = script.slice(0, statement.getStart(parsed)) + script.slice(statement.end)
  }
  const storage = new Map([['cart', [{ id: 8, number: 2, price: 12, valueStr: '标准' }]]])
  const state = { tableInfo: ref({ tableId: 5, shopId: 1, sessionToken: 'valid' }), isLogin: ref(true), mycoupon: ref({}) }
  const main = { member: { id: 7 }, DEL_COUPON() { state.mycoupon.value = {} } }
  const previews = [], submits = [], lifecycle = {}
  let nextId = 0
  const scope = vm.createContext({ ref, computed, useMainStore: () => main, storeToRefs: () => state,
    onLoad: fn => { lifecycle.load = fn }, onShow: fn => { lifecycle.show = fn }, onUnload: fn => { lifecycle.unload = fn },
    createRequestId: () => `request-${++nextId}`, ensureCartItemIds: items => items, dineCartKey: () => 'cart',
    hasPendingDineOrder: () => !!storage.get('dine-order-pending-requests')?.length,
    dineOrderBenefitPreview: payload => new Promise((resolve, reject) => previews.push({ payload, resolve, reject })),
    submitDineOrder: async entry => { submits.push(entry); return { orderId: 'one' } }, isNetworkError: () => false, setTimeout() {},
    uni: { getStorageSync: key => storage.get(key), setStorageSync: (key, value) => storage.set(key, value),
      $on() {}, $off() {}, showToast() {}, navigateTo() {}, navigateBack() {}, switchTab() {} } })
  vm.runInContext(script + '\nglobalThis.api = { useGift, changeGift, loadBenefitPreview, benefitPreview, payable, submit };', scope)
  lifecycle.load()
  return { api: scope.api, main, lifecycle, previews, submits, storage }
}
const tick = () => new Promise(resolve => setImmediate(resolve))
test('无手机号会员可主动勾选赠送额度，只提交选择而不提交抵扣金额', async () => {
  const h = fixture()
  assert.equal(h.api.useGift.value, false)
  h.api.changeGift({ detail: { value: true } })
  assert.equal(h.previews[0].payload.useGift, true)
  h.previews[0].resolve({ giftAmount: '5.00', payableAmount: '16.60', discountAmount: '2.40' }); await tick()
  assert.equal(h.api.payable.value, '16.60')
  await h.api.submit()
  assert.equal(h.submits[0].channel, 'member')
  assert.equal(h.submits[0].payload.useGift, true)
  assert.equal(h.submits[0].payload.giftAmount, undefined)
  assert.equal(h.submits[0].payload.memberId, undefined)
  assert.equal(h.submits[0].payload.mobile, undefined)
})
test('取消勾选后的迟到预览与切换账号后的旧预览不能覆盖当前金额', async () => {
  const h = fixture()
  h.api.changeGift({ detail: { value: true } })
  h.api.changeGift({ detail: { value: false } })
  h.previews[1].resolve({ giftAmount: '0.00', payableAmount: '21.60' }); await tick()
  h.previews[0].resolve({ giftAmount: '21.60', payableAmount: '0.00' }); await tick()
  assert.equal(h.api.payable.value, '21.60')
  const pending = h.api.loadBenefitPreview()
  h.main.member = { id: 8 }
  h.previews[2].resolve({ giftAmount: '99.00', payableAmount: '0.00' }); await pending
  assert.equal(h.api.benefitPreview.value, null)
})
test('页面重开恢复待提交请求的额度选择，保持原桌台及重试意愿', () => {
  const h = fixture()
  h.storage.set('dine-order-pending-requests', [{ payload: { tableId: 5, tableSessionToken: 'valid', useGift: true } }])
  h.lifecycle.show()
  assert.equal(h.api.useGift.value, true)
  assert.equal(h.previews.length, 0)
})
