const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed, watch, nextTick, effectScope } = require('../../yshop-drink-vue3/node_modules/vue')

const source = fs.readFileSync(path.join(__dirname, '../pages/order/order.vue'), 'utf8')
  .match(/<script setup>([\s\S]*?)<\/script>/)[1]
  .replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
const fixture = (logged = true) => {
  const store = { isLogin: ref(logged), member: ref({ id: 1 }), token: ref('token-one'), tableInfo: ref({ tableId: 5, sessionToken: 'table-five' }) }
  const events = {}; const requests = []; const history = []; const timers = new Map()
  let nextTimer = 0, hides = 0, stops = 0, url = '', navigation
  const notices = []
  const context = vm.createContext({
    ref, computed, watch, createOrderUpdates: () => ({ start() {}, stop() {} }), console: { warn() {} }, useMainStore: () => store, storeToRefs: value => value, formatDateTime: value => value,
    onShow: fn => { events.show = fn }, onHide: fn => { events.hide = fn }, onUnload: fn => { events.unload = fn },
    onPullDownRefresh: fn => { events.pull = fn }, onReachBottom: fn => { events.bottom = fn },
    dineTableBill: params => { const request = deferred(); requests.push({ ...request, params }); return request.promise },
    dineOrderList: params => { const request = deferred(); history.push({ ...request, params }); return request.promise },
    reservationPage: async () => ({ list: [] }),
    setTimeout: fn => { timers.set(++nextTimer, fn); return nextTimer }, clearTimeout: id => timers.delete(id),
    uni: { showLoading() {}, hideLoading() { hides++ }, stopPullDownRefresh() { stops++ }, showToast: option => notices.push(option), navigateTo: option => { url = option.url; navigation = option } }
  })
  const scope = effectScope()
  scope.run(() => vm.runInContext(source + '\nglobalThis.page = { bill, billError, orders, reservations, scope, current, hasMore, change, getOrders, detail, checkoutTable, isTableTab }', context))
  return { page: context.page, store, events, requests, history, timers, notices, navigation: () => navigation, url: () => url, hides: () => hides, stops: () => stops, close: () => { events.unload(); scope.stop() } }
}
const bill = id => ({ tableId: id, quantity: 3, paidAmount: '20.00', unpaidAmount: '30.00', orders: [{ orderNo: '19800000000000001' }, { orderNo: '19800000000000002' }] })
const flush = async () => { await nextTick(); await Promise.resolve(); await Promise.resolve() }

test('原生账单跳转失败必须提示，不能让点击无反应', () => {
  const f = fixture()
  f.page.checkoutTable()
  assert.equal(f.url(), '/pages-checkout/table/table')
  assert.equal(typeof f.navigation().fail, 'function')
  f.navigation().fail({ errMsg: 'navigateTo:fail timeout' })
  assert.equal(f.notices.length, 1)
  f.close()
})

for (const logged of [true, false]) test(`本桌账单包含全部批次，登录=${logged}，详情沿用桌台鉴权`, async () => {
  const f = fixture(logged)
  f.events.show(); assert.equal(f.requests.length, 1); assert.equal(f.history.length, 0)
  f.requests[0].resolve(bill(5)); await flush()
  assert.equal(f.page.bill.value.orders.length, 2); assert.equal(f.page.hasMore.value, false)
  f.page.detail('19800000000000002'); assert.match(f.url(), /id=19800000000000002&guest=1$/)
  f.close()
})

test('下拉刷新替换整桌账单，不追加，也不触发历史分页', async () => {
  const f = fixture(); f.events.show(); f.requests[0].resolve(bill(5)); await flush()
  f.events.pull(); f.events.bottom(); assert.equal(f.requests.length, 2)
  f.requests[1].resolve(bill(5)); await flush()
  assert.equal(f.page.bill.value.orders.length, 2); assert.equal(f.history.length, 0)
  assert.ok(f.hides() >= 2); assert.ok(f.stops() >= 2); f.close()
})

test('切换历史时忽略迟到的本桌响应，历史详情使用个人鉴权', async () => {
  const f = fixture(); f.events.show(); f.page.change({ scope: 1 }); await flush()
  assert.equal(f.history.length, 1); assert.equal(f.page.current.value, 1)
  f.history[0].resolve([{ orderId: 'mine' }]); await flush()
  f.requests[0].resolve(bill(5)); await flush()
  assert.equal(f.page.bill.value, null); assert.equal(f.page.orders.value[0].orderId, 'mine')
  f.page.detail('mine'); assert.match(f.url(), /guest=0$/); assert.equal(f.timers.size, 0); f.close()
})

test('换桌后旧响应不能覆盖新桌账单', async () => {
  const f = fixture(); f.events.show()
  f.store.tableInfo.value = { tableId: 6, sessionToken: 'table-six' }; await flush()
  assert.equal(f.requests[1].params.tableId, 6)
  f.requests[1].resolve(bill(6)); await flush(); f.requests[0].resolve(bill(5)); await flush()
  assert.equal(f.page.bill.value.tableId, 6); f.close()
})

test('账单请求失败关闭加载状态，可手动重试', async () => {
  const f = fixture(); f.events.show(); f.requests[0].reject(new Error('offline')); await flush()
  assert.match(f.page.billError.value, /账单暂不可用/); assert.ok(f.hides()); assert.ok(f.stops())
  const retry = f.page.getOrders(true); f.requests[1].resolve(bill(5)); await retry
  assert.equal(f.page.billError.value, ''); assert.equal(f.page.bill.value.tableId, 5); f.close()
})

test('返回账单时保留内容，刷新失败提示旧数据，换账号后清除', async () => {
  const f = fixture(); f.events.show(); f.requests[0].resolve(bill(5)); await flush()
  f.events.hide(); f.events.show()
  assert.equal(f.page.bill.value.tableId, 5)
  f.requests[1].reject(new Error('offline')); await flush()
  assert.equal(f.page.bill.value.tableId, 5); assert.match(f.page.billError.value, /可能不是最新/)
  f.store.token.value = 'token-two'; await flush()
  assert.equal(f.page.bill.value, null)
  f.close()
})

test('轮询期间请求不重入，页面隐藏后迟到响应不显示且不再轮询', async () => {
  const f = fixture(); f.events.show(); f.events.pull(); assert.equal(f.requests.length, 1)
  f.requests[0].resolve(bill(5)); await flush(); assert.equal(f.requests.length, 2)
  f.requests[1].resolve(bill(5)); await flush(); assert.equal(f.timers.size, 1)
  const timer = [...f.timers.values()][0]; timer(); assert.equal(f.requests.length, 3)
  f.events.hide(); f.requests[2].resolve(bill(6)); await flush()
  assert.equal(f.page.bill.value.tableId, 5); assert.equal(f.timers.size, 0); f.close()
})

const staffFixture = () => {
  const requests = []; let unload
  const source = fs.readFileSync(path.join(__dirname, '../../yshop-drink-staff-uniapp-vue3/pages/order/detail.vue'), 'utf8')
    .match(/<script setup>([\s\S]*?)<\/script>/)[1].replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
  const context = vm.createContext({ ref, computed, onHide() {}, staffSecureWebSocketUrl: () => 'ws://mock', createStaffSync: () => ({ start() {}, stop() {}, refresh: async () => {} }), onShow() {}, onLoad() {}, onUnload: fn => { unload = fn },
    staffTableBill: id => { const request = deferred(); requests.push({ ...request, id }); return request.promise },
    uni: { closeSocket() {} }
  })
  vm.runInContext(source + '\nglobalThis.page = { bill, billError, tableId, loadBill }', context)
  context.page.tableId.value = '5'
  return { page: context.page, requests, unload: () => unload() }
}

test('员工整桌账单忽略较早请求的迟到响应，失败后仍可重试', async () => {
  const f = staffFixture(); const first = f.page.loadBill(); const second = f.page.loadBill()
  f.requests[1].resolve(bill(5)); await second
  f.requests[0].resolve(bill(6)); await first; assert.equal(f.page.bill.value.tableId, 5)
  const failed = f.page.loadBill(); f.requests[2].reject(new Error('offline')); await failed
  assert.equal(f.page.bill.value, null); assert.match(f.page.billError.value, /暂不可用/)
  const retry = f.page.loadBill(); f.requests[3].resolve(bill(5)); await retry
  assert.equal(f.page.bill.value.orders.length, 2); assert.equal(f.page.billError.value, '')
})

test('员工页面卸载后不写入未完成账单请求', async () => {
  const f = staffFixture(); const pending = f.page.loadBill(); f.unload()
  f.requests[0].resolve(bill(5)); await pending; assert.equal(f.page.bill.value, null)
})

test('同步读取账单失败会通知同步控制器，不能把缺失制作备注当作同步成功', async () => {
  const f = staffFixture(); const pending = f.page.loadBill(() => true, true)
  f.requests[0].reject(new Error('bill-unavailable')); await assert.rejects(pending)
  assert.equal(f.page.bill.value, null); assert.match(f.page.billError.value, /暂不可用/)
})
