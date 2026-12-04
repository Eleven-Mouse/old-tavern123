const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')

const helper = fs.readFileSync(path.join(__dirname, '../utils/product-options.js'), 'utf8').replace('export const', 'const')
const productOptions = vm.runInNewContext(helper + '\nproductOptions')
const queueSource = fs.readFileSync(path.join(__dirname, '../utils/offline-queue-core.js'), 'utf8').replace('export function', 'function')
const createOfflineQueue = vm.runInNewContext(queueSource + '\ncreateOfflineQueue')
const product = () => ({ id: 9, storeName: '测试饮品', price: '18.00', productValue: { '小杯,常规': { price: '20.10', stock: 4 }, '大杯,常规': { price: '35.20', stock: 6 } } })
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }

function harness(page, overrides = {}) {
  const hooks = {}, sent = [], toasts = [], storage = new Map([['staffUserId', 1], ['staffAccessToken', 'token']]), routes = []
  const source = fs.readFileSync(path.join(__dirname, `../pages/order/${page}.vue`), 'utf8')
    .match(/<script setup>([\s\S]*?)<\/script>/)[1].replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
  const api = name => async data => { sent.push({ name, data: JSON.parse(JSON.stringify(data)) }); return {} }
  const context = {
    ref, computed, productOptions, onHide() {}, staffSecureWebSocketUrl: () => 'ws://mock', createStaffSync: ({ load }) => ({ start() {}, stop() {}, refresh: () => load({ isCurrent: () => true }) }), onLoad: fn => { hooks.load = fn }, onShow() {}, onUnload() {}, setTimeout() {},
    uni: { showToast: value => toasts.push(value.title), getStorageSync: key => storage.get(key), setStorageSync: (key, value) => storage.set(key, value), removeStorageSync: key => storage.delete(key), navigateTo: r => routes.push(r.url) },
    offlineContext: async () => ({ staffId: 1, sessionToken: 'original-session' }),
    staffSubmitDineOrder: api('guest'), staffAddDineItems: api('guest-add'), staffSubmitMemberOrder: api('member'), staffAddMemberItems: api('member-add'),
    staffProductionItemOp: async (id, data) => { sent.push({ name: 'exchange', id, data: JSON.parse(JSON.stringify(data)) }) },
    staffTableList: async () => [{ tableId: 5, shopId: 1, tableCode: 'A05' }],
    staffGoods: async () => [{ id: 1, goodsList: [product()] }],
    staffTableOverview: async () => ({ permissions: { create: true, operate: true }, bill: { orders: [] }, orders: [], tablePayment: null }),
    staffTableBill: async () => ({ orders: [] }),
    ...overrides
  }
  let saved = []
  context.queue = createOfflineQueue({ read: () => structuredClone(saved), write: data => { saved = structuredClone(data) }, identity: () => ({ staffId: 1, token: 'token' }), send: overrides.offlineSend || (async data => { sent.push({ name: 'offline', data: JSON.parse(JSON.stringify(data)) }); return { status: 'DELIVERED', orderId: 'one' } }), query: async () => ({ status: 'RESERVED' }), cancel: async () => ({ status: 'CANCELLED' }) })
  const names = page === 'create'
    ? 'context, table, tables, goods, goodsLoading, loadGoods, cart, remark, member, memberKeyword, addMode, submitting, totalPrice, totalQuantity, selectedProduct, selectedSpecIndex, selectedSku, selectedNumber, selectedRemark, openProduct, selectSpec, addSelected, changeCartQuantity, selectTable, submit'
    : 'syncState, tableId, exchangeItem, exchangeProduct, exchangeProducts, exchangeSpecIndex, exchangeSku, exchangeReason, loading, exchange, selectExchange, selectExchangeSpec, confirmExchange, bill, billEntry, billLine, pendingItemOp, retryItemOp, runItemOp, canAdjust, permissions'
  vm.runInNewContext(source + '\nglobalThis.page = { ' + names + ' }', context)
  const state = context.page
  if (page === 'create') { state.table.value = { tableId: 5, shopId: 1, currentOrderId: 99 }; state.context.value = { staffId: 1, sessionToken: 'original-session' } }
  else { state.tableId.value = '5'; state.syncState.value.stale = false }
  return { page: state, hooks, sent, toasts, routes, storage, queue: context.queue }
}

function add(page, spec = 1, note = '少冰', count = 1) {
  page.openProduct(product()); page.selectSpec({ detail: { value: spec + 1 } })
  page.selectedRemark.value = note; page.selectedNumber.value = count; page.addSelected()
}

test('规格价格来自SKU，零元可选；库存不足、缺价和空规格不伪造可售状态', () => {
  const options = productOptions({ productValue: { free: { price: 0, stock: 1 }, sold: { price: 10, stock: 0 }, missing: { stock: 10 }, invalid: { price: 'bad', stock: 10 }, '': { price: 1, stock: 1 } } })
  assert.equal(options[0].available, true); assert.equal(options[0].price, 0)
  assert.ok(options.slice(1).every(option => !option.available))
  assert.equal(productOptions(null).length, 0)
})

test('多规格必须明确选择，添加大杯使用其价格而非商品基础价或首规格', () => {
  const { page, toasts } = harness('create')
  page.openProduct(product()); assert.equal(page.selectedSpecIndex.value, -1)
  page.addSelected(); assert.equal(page.cart.value.length, 0); assert.match(toasts.at(-1), /请选择/)
  page.selectSpec({ detail: { value: 2 } }); page.addSelected()
  assert.equal(page.cart.value[0].spec, '大杯,常规'); assert.equal(page.totalPrice.value, '35.20')
})

test('同商品不同规格或备注独立成行，相同条目合并且增减只作用于选中行', () => {
  const { page } = harness('create')
  add(page, 0, '少冰'); add(page, 1, '少冰'); add(page, 1, '去冰'); add(page, 1, '少冰')
  assert.equal(page.cart.value.length, 3); assert.equal(new Set(page.cart.value.map(row => row.lineId)).size, 3)
  assert.equal(page.cart.value[1].number, 2); assert.equal(page.totalPrice.value, '125.70')
  page.changeCartQuantity(page.cart.value[2], -1)
  assert.equal(page.cart.value.length, 2); assert.equal(page.cart.value[1].number, 2)
  assert.equal(page.totalQuantity.value, 3)
})

test('占位选项与首规格分离，第一规格和单规格都可正确加入', () => {
  const { page } = harness('create')
  page.openProduct(product()); page.selectSpec({ detail: { value: 0 } }); page.addSelected()
  assert.equal(page.cart.value.length, 0)
  page.selectSpec({ detail: { value: 1 } }); page.addSelected()
  assert.equal(page.cart.value[0].spec, '小杯,常规')
  const single = { id: 10, storeName: '单规格饮品', productValue: { '标准': { price: 12, stock: 2 } } }
  page.openProduct(single); assert.equal(page.selectedSpecIndex.value, 0); page.addSelected()
  assert.equal(page.cart.value[1].spec, '标准'); assert.equal(page.totalPrice.value, '32.10')
})

test('售罄商品不打开选择面板，不能沿用上一商品的规格', () => {
  const { page, toasts } = harness('create')
  page.openProduct({ id: 10, productValue: { 标准: { price: 12, stock: 0 } } })
  assert.equal(page.selectedProduct.value, null); assert.match(toasts.at(-1), /暂无可售规格/)
})

test('库存按同一SKU所有备注行合计，增加数量与新备注都不能绕过', () => {
  const { page, toasts } = harness('create')
  add(page, 0, '少冰', 3); add(page, 0, '去冰', 1); add(page, 0, '多冰', 1)
  assert.equal(page.cart.value.length, 2); assert.equal(page.totalQuantity.value, 4)
  page.changeCartQuantity(page.cart.value[1], 1); assert.equal(page.totalQuantity.value, 4)
  assert.match(toasts.at(-1), /库存不足/)
})

for (const member of [false, true]) for (const addMode of [false, true]) test(`离线兼容端点保持规格、数量和备注逐项对应，会员=${member}，加单=${addMode}`, async () => {
  const { page, sent } = harness('create')
  add(page, 1, '少冰', 2); add(page, 0, '无酒精', 1)
  page.member.value = member ? { memberId: 7 } : null; page.addMode.value = addMode
  page.remark.value = '整桌有过敏要求'
  await page.submit()
  assert.equal(sent.length, 1); assert.equal(sent[0].name, 'offline')
  const envelope = sent[0].data, order = envelope.order
  assert.deepEqual(order.productId, ['9', '9'])
  assert.deepEqual(order.spec, ['大杯|常规', '小杯|常规'])
  assert.deepEqual(order.number, ['2', '1']); assert.deepEqual(order.itemRemark, ['少冰', '无酒精'])
  assert.equal(order.remark, '整桌有过敏要求'); assert.equal(order.tableId, 5)
  assert.equal(envelope.memberId, member ? 7 : 0)
  assert.equal(envelope.targetOrderId, addMode ? 99 : null)
  assert.equal(envelope.sessionToken, 'original-session')
  assert.deepEqual(envelope.expectedPrices, ['35.2', '20.1'])
})

test('响应未返回禁止重复提交及修改清单，未知结果只能进入原待提交请求', async () => {
  const pending = deferred(); const payloads = []
  const { page, routes, queue } = harness('create', { offlineSend: data => { payloads.push({ ...data }); return pending.promise } })
  add(page); const sending = page.submit(); await page.submit()
  page.changeCartQuantity(page.cart.value[0], 1); page.openProduct(product())
  assert.equal(page.cart.value[0].number, 1); assert.equal(page.selectedProduct.value, null)
  assert.equal(payloads.length, 1)
  pending.reject(new Error('offline')); await sending
  await page.submit()
  assert.equal(payloads.length, 1); assert.equal(queue.list()[0].id, payloads[0].requestId)
  assert.equal(queue.list()[0].state, 'UNKNOWN'); assert.equal(routes.at(-1), '/pages/order/pending')
})

for (const failure of [
  Object.assign(new Error('没有该操作权限'), { business: true }),
  Object.assign(new Error('登录已失效'), { auth: true }),
  new Error('服务暂不可用')
]) test(`桌台会话失败保留真实原因，不使用旧缓存：${failure.message}`, async () => {
  let goodsCalls = 0
  const h = harness('create', {
    offlineContext: async () => { throw failure },
    staffGoods: async () => { goodsCalls++; return [] }
  })
  h.storage.set('staffUserId', 1)
  h.storage.set('staff-menu-1-5', { context: { staffId: 1, sessionToken: 'cached' }, goods: [{ goodsList: [product()] }] })
  await h.page.loadGoods()
  assert.equal(goodsCalls, 0)
  assert.equal(h.page.goods.value.length, 0)
  assert.equal(h.page.context.value, null)
  assert.ok(h.toasts.at(-1).includes(failure.message))
  assert.doesNotMatch(h.toasts.at(-1), /无法离线选品/)
  assert.equal(h.page.goodsLoading.value, false)
})

test('菜单服务拒绝时不回退缓存，并指出菜单加载失败', async () => {
  const h = harness('create', { staffGoods: async () => { throw new Error('菜单服务异常') } })
  await h.page.loadGoods()
  assert.equal(h.page.goods.value.length, 0)
  assert.equal(h.page.context.value, null)
  assert.match(h.toasts.at(-1), /加载菜单失败.*菜单服务异常/)
})

test('网络传输失败可以读取当前员工当前桌台的缓存', async () => {
  const h = harness('create', { offlineContext: async () => { throw Object.assign(new Error('断网'), { cause: { errMsg: 'request:fail' } }) } })
  h.storage.set('staffUserId', 1)
  h.storage.set('staff-menu-1-5', { context: { staffId: 1, sessionToken: 'cached' }, goods: [{ goodsList: [product()] }] })
  await h.page.loadGoods()
  assert.equal(h.page.context.value.sessionToken, 'cached')
  assert.equal(h.page.goods.value.length, 1)
})

test('菜单迟到响应遇到账号切换时不能回填', async () => {
  const pending = deferred()
  const h = harness('create', { staffGoods: () => pending.promise })
  h.storage.set('staffAccessToken', 'original')
  const loading = h.page.loadGoods()
  await new Promise(resolve => setImmediate(resolve))
  h.storage.set('staffAccessToken', 'another')
  pending.resolve([{ goodsList: [product()] }])
  await loading
  assert.equal(h.page.goods.value.length, 0)
  assert.equal(h.page.context.value, null)
})

test('切桌先清空旧商品和清单，加载失败解除忙碌状态，不能带旧店商品提交', async () => {
  const pending = deferred(); const { page } = harness('create', { staffGoods: () => pending.promise })
  add(page); page.goods.value = [{ goodsList: [product()] }]; page.tables.value = [{ tableId: 6, shopId: 2 }]
  const changing = page.selectTable({ detail: { value: 1 } })
  assert.equal(page.cart.value.length, 0); assert.equal(page.goods.value.length, 0); assert.equal(page.goodsLoading.value, true)
  pending.reject(new Error('offline')); await changing
  assert.equal(page.goodsLoading.value, false); assert.equal(page.cart.value.length, 0)
})

const exchangeOrder = { orderId: 100, orderNo: '19800000000000001', orderState: 30 }
const exchangeLine = { itemId: 200, title: '原饮品', number: 2 }
test('调整响应丢失只重试原请求，保留版本和桌台；账号切换不能重发', async () => {
  const sent = []
  let broken = true
  const { page, storage } = harness('detail', { staffProductionItemOp: async (id, data) => {
    sent.push(JSON.parse(JSON.stringify({ id, data })))
    if (broken) throw new Error('响应丢失')
  } })
  const order = { ...exchangeOrder, stateVersion: 7 }
  await page.runItemOp(order, exchangeLine, 'REFUND')
  assert.ok(page.pendingItemOp.value)
  assert.equal(sent[0].data.expectedVersion, 7)
  assert.equal(sent[0].data.expectedTableId, 5)
  await page.runItemOp(order, exchangeLine, 'REFUND')
  assert.equal(sent.length, 1)
  storage.set('staffUserId', 2)
  await page.retryItemOp()
  assert.equal(sent.length, 1)
  storage.set('staffUserId', 1); broken = false
  await page.retryItemOp()
  assert.deepEqual(sent[1], sent[0])
  assert.equal(page.pendingItemOp.value, null)
  assert.equal(storage.has('pending-item-op:1:5'), false)
})

test('新加单待处理时已接单明细仍能调整，历史待确认明细不可绕过', () => {
  const { page } = harness('detail')
  page.permissions.value.edit = true
  const order = { orderState: 10, batches: [{ batchId: 1, state: 20 }, { batchId: 2, state: 10 }] }
  assert.equal(page.canAdjust(order, { batchId: 1 }), true)
  assert.equal(page.canAdjust(order, { batchId: 2 }), false)
  assert.equal(page.canAdjust({ ...order, orderState: 60 }, { batchId: 1 }), false)
})
test('选换酒商品不会立即改单，多规格须先选；免确认下原因选填', async () => {
  const { page, sent } = harness('detail')
  await page.exchange(exchangeOrder, exchangeLine); await page.selectExchange({ detail: { value: 1 } })
  assert.equal(page.exchangeSpecIndex.value, -1); assert.equal(sent.length, 0)
  await page.confirmExchange(); assert.equal(sent.length, 0)
  page.selectExchangeSpec({ detail: { value: 2 } }); await page.confirmExchange()
  assert.equal(sent.length, 1); assert.equal(sent[0].data.newSpec, '大杯|常规'); assert.equal(sent[0].data.newProductId, 9)
  assert.equal(sent[0].data.itemId, 200); assert.equal(sent[0].data.reason, undefined); assert.equal(page.exchangeItem.value, null)
  page.exchangeReason.value && assert.ok(true)
})

test('换酒库存必须覆盖原条目全部数量，失败时保留选择与原因以便核对', async () => {
  const { page, sent, toasts, storage } = harness('detail', { staffProductionItemOp: async () => { throw new Error('conflict') } })
  await page.exchange(exchangeOrder, { ...exchangeLine, number: 5 }); await page.selectExchange({ detail: { value: 1 } })
  page.selectExchangeSpec({ detail: { value: 1 } }); page.exchangeReason.value = '换酒'
  await page.confirmExchange(); assert.equal(sent.length, 0); assert.match(toasts.at(-1), /库存不足/)
  page.selectExchangeSpec({ detail: { value: 2 } }); await page.confirmExchange()
  assert.match(toasts.at(-1), /待核实/)
  assert.ok(storage.get('pending-item-op:1:5'))
  assert.equal(page.loading.value, false); assert.equal(page.exchangeReason.value, '换酒'); assert.ok(page.exchangeItem.value)
})

test('制作备注按业务订单号和明细ID匹配，不把同名商品的备注串到另一笔', () => {
  const { page } = harness('detail')
  page.bill.value = { orders: [{ orderNo: exchangeOrder.orderNo, remark: '整桌花生过敏', items: [{ id: 200, remark: '无酒精' }, { id: 201, remark: '正常' }] }, { orderNo: 'other', remark: '其他桌要求', items: [{ id: 200, remark: '多冰' }] }] }
  assert.equal(page.billEntry(exchangeOrder).remark, '整桌花生过敏')
  assert.equal(page.billLine(exchangeOrder, exchangeLine).remark, '无酒精')
  assert.equal(page.billLine(exchangeOrder, { itemId: 201 }).remark, '正常')
  assert.equal(page.billEntry({ orderNo: 'unknown' }), undefined)
})


test('换酒选择期间数据过期，确认不会发请求且保留选择供刷新核对', async () => {
  const { page, sent, toasts } = harness('detail')
  await page.exchange(exchangeOrder, exchangeLine); await page.selectExchange({ detail: { value: 1 } })
  page.selectExchangeSpec({ detail: { value: 2 } }); page.exchangeReason.value = '换酒'
  page.syncState.value.stale = true
  await page.confirmExchange()
  assert.equal(sent.length, 0); assert.ok(page.exchangeItem.value); assert.match(toasts.at(-1), /数据未更新/)
})
