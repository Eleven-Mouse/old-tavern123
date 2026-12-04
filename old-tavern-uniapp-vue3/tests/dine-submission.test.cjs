const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const path = require('node:path')

const root = path.resolve(__dirname, '..')
const cartKey = 'dine-cart:' + JSON.stringify(['5', 'session', '7'])
function harness(initialCart = [], existingStorage) {
  const storage = existingStorage || new Map([[cartKey, structuredClone(initialCart)]])
  const requests = []
  const notices = []
  const main = { isLogin: true, member: { id: 7 }, tableInfo: { tableId: 5, sessionToken: 'session' }, DEL_COUPON() {} }
  const api = payload => new Promise((resolve, reject) => requests.push({ payload, resolve, reject }))
  const scope = {
    dineOrderGuestSubmit: api, dineOrderSubmit: api, dineOrderBenefitSubmit: api, useMainStore: () => main,
    uni: { getStorageSync: key => structuredClone(storage.get(key)),
      setStorageSync: (key, value) => storage.set(key, structuredClone(value)),
      removeStorageSync: key => storage.delete(key), showToast: notice => notices.push(notice), $emit() {} }
  }
  vm.createContext(scope)
  for (const file of ['utils/cart.js', 'utils/dine-order.js']) {
    if (fs.existsSync(path.join(root, file))) {
      const source = fs.readFileSync(path.join(root, file), 'utf8')
        .replace(/^import .*$/gm, '').replace(/export /g, '')
      vm.runInContext(source, scope, { filename: file })
    }
  }
  vm.runInContext('globalThis.api = { submitDineOrder, retryPendingDineOrders, retryTablePendingDineOrders, ensureCartItemIds };', scope)
  return { storage, requests, main, notices, api: scope.api }
}
const item = (extra = {}) => ({ id: 8, valueStr: '单杯', itemRemark: '少冰', number: 2, cartItemId: 'line-a', ...extra })
const entry = (extra = {}) => ({ channel: 'guest', payload: { tableId: 5, shopId: '1', tableSessionToken: 'session',
  productId: ['8'], spec: ['单杯'], number: ['2'], itemRemark: ['少冰'], requestId: 'original', ...extra } })
const tick = () => new Promise(resolve => setImmediate(resolve))

test('并桌关闭凭证后保留原请求供核对，换到目标桌也不自动改写或补交', async () => {
  const h = harness([item()])
  const pending = h.api.submitDineOrder(entry())
  h.requests[0].reject({ data: { code: 1008016108 }, res: {} })
  await assert.rejects(pending)
  const saved = h.storage.get('dine-order-pending-requests')[0]
  assert.equal(saved.requiresReview, true)
  assert.equal(saved.payload.tableId, 5)
  assert.equal(saved.payload.tableSessionToken, 'session')
  h.main.tableInfo = { tableId: 7, sessionToken: 'target-session' }
  await h.api.retryPendingDineOrders()
  assert.equal(h.requests.length, 1)
  assert.equal(h.storage.get('dine-order-pending-requests').length, 1)
})

test('原请求已成功但响应丢失，并桌后核对原结果只消费原购物车', async () => {
  const h = harness([item()])
  const pending = h.api.submitDineOrder(entry())
  h.requests[0].reject({ status: 0 }); await assert.rejects(pending)
  h.main.tableInfo = { tableId: 7, sessionToken: 'target-session' }
  const targetKey = 'dine-cart:' + JSON.stringify(['7', 'target-session', '7'])
  h.storage.set(targetKey, [item({ cartItemId: 'new-cart' })])
  const checking = h.api.retryPendingDineOrders()
  assert.equal(h.requests[1].payload.requestId, 'original')
  assert.equal(h.requests[1].payload.tableId, 5)
  h.requests[1].resolve({ orderId: 'merged-target-order' }); await checking
  assert.equal(h.storage.get('dine-order-pending-requests').length, 0)
  assert.equal(h.storage.get(targetKey)[0].cartItemId, 'new-cart')
})

test('lost response and manual retry reuse the persisted request across page reopen', async () => {
  const h = harness([item()])
  const first = h.api.submitDineOrder(entry())
  h.requests[0].reject({ status: 0 }); await assert.rejects(first)
  const reopened = harness([], h.storage)
  const retry = reopened.api.submitDineOrder(entry({ requestId: 'new-click' }))
  assert.equal(reopened.requests[0].payload.requestId, 'original')
  reopened.requests[0].resolve({ orderId: 'business-no' }); await retry
  assert.equal(h.storage.get('dine-order-pending-requests').length, 0)
  assert.equal(h.storage.get(cartKey).length, 0)
})

test('manual and background retries share one in-flight request', async () => {
  const h = harness([item()])
  const first = h.api.submitDineOrder(entry())
  const retry = h.api.retryPendingDineOrders()
  assert.equal(h.requests.length, 1)
  h.requests[0].resolve({ orderId: 'one' }); await Promise.all([first, retry])
})

test('success preserves newly added quantity, another remark and a replaced cart row', async () => {
  const h = harness([item()])
  const first = h.api.submitDineOrder(entry())
  h.storage.set(cartKey, [item({ number: 3 }), item({ cartItemId: 'line-b', itemRemark: '正常冰' })])
  h.requests[0].resolve({ orderId: 'one' }); await first
  assert.equal(h.storage.get(cartKey)[0].number, 1)
  assert.equal(h.storage.get(cartKey)[1].number, 2)

  const again = h.api.submitDineOrder(entry({ requestId: 'again', number: ['1'] }))
  h.storage.set(cartKey, [item({ cartItemId: 'replacement', number: 1 })])
  h.requests[1].resolve({ orderId: 'two' }); await again
  assert.equal(h.storage.get(cartKey)[0].cartItemId, 'replacement')
})

test('a request queued during replay is not overwritten by the older queue snapshot', async () => {
  const h = harness([item()])
  const a = h.api.submitDineOrder(entry()); h.requests[0].reject({ status: 0 }); await assert.rejects(a)
  const replay = h.api.retryPendingDineOrders()
  h.storage.set(cartKey, [item({ id: 9, cartItemId: 'line-b' })])
  const b = h.api.submitDineOrder(entry({ productId: ['9'], requestId: 'b' }))
  h.requests[2].reject({ status: 0 }); await assert.rejects(b)
  h.requests[1].resolve({ orderId: 'a' }); await replay
  assert.equal(h.storage.get('dine-order-pending-requests').length, 1)
  assert.equal(h.storage.get('dine-order-pending-requests')[0].payload.requestId, 'b')
})

test('business rejection retains cart and does not schedule background retries', async () => {
  const h = harness([item()])
  const first = h.api.submitDineOrder(entry())
  h.requests[0].reject({ data: { code: 400 }, res: {} }); await assert.rejects(first)
  await h.api.retryPendingDineOrders()
  assert.equal(h.requests.length, 1)
  assert.equal(h.storage.get(cartKey)[0].number, 2)
})

test('member queue is not replayed under another member identity', async () => {
  const h = harness([item()])
  const first = h.api.submitDineOrder({ ...entry(), channel: 'member' })
  h.requests[0].reject({ status: 0 }); await assert.rejects(first)
  h.main.member = { id: 9 }
  await h.api.retryPendingDineOrders(); await tick()
  assert.equal(h.requests.length, 1)
  assert.equal(h.storage.get('dine-order-pending-requests').length, 1)
})

test('cart line identity survives reload and distinguishes the same SKU with another remark', () => {
  const h = harness()
  const rows = h.api.ensureCartItemIds([item(), item({ cartItemId: undefined, itemRemark: '无糖' })])
  const reloaded = h.api.ensureCartItemIds(structuredClone(rows))
  assert.notEqual(rows[0].cartItemId, rows[1].cartItemId)
  assert.equal(rows[1].cartItemId, reloaded[1].cartItemId)
})

test('retry after changing the quantity resends original payload and keeps additions', async () => {
  const h = harness([item()])
  const first = h.api.submitDineOrder(entry()); h.requests[0].reject({ status: 0 }); await assert.rejects(first)
  h.storage.set(cartKey, [item({ number: 3 })])
  const retry = h.api.submitDineOrder(entry({ requestId: 'different', number: ['3'] }))
  assert.equal(h.requests[1].payload.requestId, 'original')
  assert.equal(h.requests[1].payload.number[0], '2')
  h.requests[1].resolve({ orderId: 'one' }); await retry
  assert.equal(h.storage.get(cartKey)[0].number, 1)
})

test('a stale checkout snapshot cannot consume unrelated cart items', async () => {
  const h = harness([item(), item({ id: 9, cartItemId: 'new-line' })])
  const first = h.api.submitDineOrder(entry())
  h.requests[0].resolve({ orderId: 'one' }); await first
  assert.equal(h.storage.get(cartKey).length, 1)
  assert.equal(h.storage.get(cartKey)[0].id, 9)
})

test('actual cart buttons change only the selected row and rendering distinguishes remarks', () => {
  const source = fs.readFileSync(path.join(root, 'pages/menu/menu.vue'), 'utf8')
  const functions = source.slice(source.indexOf('const handleCartItemAdd ='), source.indexOf('const toPay ='))
  const rows = [item(), item({ valueStr: '双杯', cartItemId: 'line-b' }), item({ itemRemark: '无糖', cartItemId: 'line-c' })]
  const scope = { cart: { value: rows }, cartPopupVisible: { value: true }, main: {}, dineCartKey: () => 'cart', uni: { setStorageSync() {} } }
  vm.createContext(scope)
  vm.runInContext(functions + '\nhandleCartItemReduce(1); handleCartItemAdd(2);', scope)
  assert.deepEqual(rows.map(row => row.number), [2, 1, 3])
  assert.match(source, /:key="item.cartItemId \|\| cartItemKey\(item\)"/)
})

test('login completing after a guest timeout still retries the original guest request', async () => {
  const h = harness([item()])
  const first = h.api.submitDineOrder(entry()); h.requests[0].reject({ status: 0 }); await assert.rejects(first)
  const retry = h.api.submitDineOrder({ ...entry({ requestId: 'new-member-click' }), channel: 'member' })
  assert.equal(h.requests[1].payload.requestId, 'original')
  h.requests[1].resolve({ orderId: 'one' }); await retry
  assert.equal(h.storage.get('dine-order-pending-requests').length, 0)
})

test('manual retry never submits a member request under a different member', async () => {
  const h = harness([item()])
  const first = h.api.submitDineOrder({ ...entry(), channel: 'member' })
  h.requests[0].reject({ status: 0 }); await assert.rejects(first)
  h.main.member = { id: 9 }
  assert.throws(() => h.api.submitDineOrder({ ...entry({ requestId: 'new-member' }), channel: 'member' }))
  assert.equal(h.requests.length, 1)
})

test('replay skips an entry already completed manually and never consumes its cart twice', async () => {
  const h = harness([item()])
  const a = h.api.submitDineOrder(entry()); h.requests[0].reject({ status: 0 }); await assert.rejects(a)
  h.storage.set(cartKey, [item({ id: 9, cartItemId: 'line-b' })])
  const bEntry = entry({ productId: ['9'], requestId: 'b' })
  const b = h.api.submitDineOrder(bEntry); h.requests[1].reject({ status: 0 }); await assert.rejects(b)
  const replay = h.api.retryPendingDineOrders()
  const manual = h.api.submitDineOrder(bEntry)
  h.storage.set(cartKey, [item({ id: 9, cartItemId: 'line-b', number: 3 })])
  h.requests[3].resolve({ orderId: 'b' }); await manual
  h.requests[2].resolve({ orderId: 'a' }); await replay
  assert.equal(h.requests.length, 4)
  assert.equal(h.storage.get(cartKey)[0].number, 1)
})


test('赠送额度选择随原请求持久化，断网重试不能改变原意愿', async () => {
  const h = harness([item()])
  const first = h.api.submitDineOrder({ ...entry({ useGift: true }), channel: 'member' })
  assert.equal(h.requests[0].payload.useGift, true)
  h.requests[0].reject({ status: 0 }); await assert.rejects(first)
  const retry = h.api.submitDineOrder({ ...entry({ useGift: false, requestId: 'new-choice' }), channel: 'member' })
  assert.equal(h.requests[1].payload.useGift, true)
  assert.equal(h.requests[1].payload.requestId, 'original')
  h.requests[1].resolve({ orderId: 'one' }); await retry
})


test('旧桌订单迟到成功不会扣减新桌购物车，即使行标识相同', async () => {
  const h = harness([item()])
  const sending = h.api.submitDineOrder(entry())
  h.main.tableInfo = { tableId: 6, sessionToken: 'new-session' }
  const newKey = 'dine-cart:' + JSON.stringify(['6', 'new-session', '7'])
  h.storage.set(newKey, [item({ number: 3 })])
  h.requests[0].resolve({ orderId: 'one' }); await sending
  assert.equal(h.storage.get(newKey)[0].number, 3)
  assert.equal(h.storage.get(cartKey).length, 0)
  assert.equal(h.storage.get('dine-order-pending-requests').length, 0)
})

test('旧会员订单迟到成功不会扣减新会员购物车', async () => {
  const h = harness([item()])
  const sending = h.api.submitDineOrder({ ...entry(), channel: 'member' })
  h.main.member = { id: 9 }
  const newKey = 'dine-cart:' + JSON.stringify(['5', 'session', '9'])
  h.storage.set(newKey, [item({ number: 3 })])
  h.requests[0].resolve({ orderId: 'one' }); await sending
  assert.equal(h.storage.get(newKey)[0].number, 3)
  assert.equal(h.storage.get(cartKey).length, 0)
})


test('换桌使用独立购物车，旧请求成功只扣减原桌', async () => {
  const h = harness([item()])
  const sending = h.api.submitDineOrder(entry())
  h.main.tableInfo = { tableId: 6, sessionToken: 'new-session' }
  const nextKey = 'dine-cart:' + JSON.stringify(['6', 'new-session', '7'])
  h.storage.set(nextKey, [item({ number: 4 })])
  h.requests[0].resolve({ orderId: 'ok' }); await sending
  assert.equal(h.storage.get(cartKey).length, 0)
  assert.equal(h.storage.get(nextKey)[0].number, 4)
})

test('旧版无归属待确认请求保留，禁止在同一会话重复提交', () => {
  const h = harness([item()])
  h.storage.set('dine-order-pending-requests', [{ ...entry(), cart: [item()] }])
  assert.throws(() => h.api.submitDineOrder(entry({ requestId: 'new' })))
  assert.equal(h.requests.length, 0)
  assert.equal(h.storage.get('dine-order-pending-requests')[0].payload.requestId, 'original')
})


test('手动重试旧版待提交订单使用原编号，不重试其他桌', async () => {
  const h = harness([item()])
  const old = { ...entry(), cart: [item()] }
  const other = { ...entry({ tableId: 6, tableSessionToken: 'other', requestId: 'other' }), cart: [item()] }
  h.storage.set('dine-order-pending-requests', [old, other])
  const retry = h.api.retryTablePendingDineOrders(5, 'session')
  assert.equal(h.requests.length, 1)
  assert.equal(h.requests[0].payload.requestId, 'original')
  h.requests[0].resolve({ orderId: 'ok' })
  assert.equal(await retry, true)
  assert.equal(h.storage.get('dine-order-pending-requests')[0].payload.requestId, 'other')
})


test('手动重试不在其他会员身份下发送，网络失败保留原请求', async () => {
  const h = harness([item()])
  const original = { ...entry(), channel: 'member', memberId: 7, cart: [item()] }
  h.storage.set('dine-order-pending-requests', [original])
  h.main.member = { id: 9 }
  assert.equal(await h.api.retryTablePendingDineOrders(5, 'session'), false)
  assert.equal(h.requests.length, 0)
  h.main.member = { id: 7 }
  const retry = h.api.retryTablePendingDineOrders(5, 'session')
  assert.equal(h.requests[0].payload.requestId, 'original')
  h.requests[0].reject({ status: 0 })
  assert.equal(await retry, false)
  assert.equal(h.storage.get('dine-order-pending-requests')[0].payload.requestId, 'original')
})

test('批量重试过程中换桌，不再发送后续原桌请求', async () => {
  const h = harness([item()])
  h.storage.set('dine-order-pending-requests', [
    { ...entry(), cart: [item()] },
    { ...entry({ requestId: 'second' }), cart: [item()] }
  ])
  const retry = h.api.retryTablePendingDineOrders(5, 'session')
  h.main.tableInfo = { tableId: 6, sessionToken: 'new' }
  h.requests[0].resolve({ orderId: 'one' })
  assert.equal(await retry, false)
  assert.equal(h.requests.length, 1)
  assert.equal(h.storage.get('dine-order-pending-requests')[0].payload.requestId, 'second')
})
