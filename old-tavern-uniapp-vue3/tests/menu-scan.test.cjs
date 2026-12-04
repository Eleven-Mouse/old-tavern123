const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed, nextTick } = require('../../yshop-drink-vue3/node_modules/vue')

const source = fs.readFileSync(path.join(__dirname, '../pages/menu/menu.vue'), 'utf8')
  .match(/<script setup>([\s\S]*?)<\/script>/)[1]
  .replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
const table = id => ({ tableId: id, shopId: id, tableCode: String(id), sessionToken: `session-${id}` })
const deferred = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { promise, resolve } }

function fixture(options = {}) {
  const storage = new Map([['privacy-notice-read', true], ['tableInfo', table(1)]])
  const events = {}, notices = [], requests = [], navigation = []
  const main = {
    orderType: ref('desk'), address: ref({}), store: ref({ id: 1 }), tableInfo: ref(table(1)),
    SET_TABLE_INFO(value) { this.tableInfo.value = value; this.orderType.value = 'desk'; storage.set('tableInfo', value) },
    CLEAR_TABLE_INFO() { this.tableInfo.value = {}; this.orderType.value = 'takein'; storage.delete('tableInfo') },
    SET_STORE(value) { this.store.value = value }
  }
  const context = vm.createContext({
    ref, computed, nextTick, watch() {}, useMainStore: () => main, storeToRefs: s => s,
    onLoad: fn => { events.load = fn }, onShow: fn => { events.show = fn },
    onHide() {}, onUnload() {}, onPullDownRefresh() {},
    formatDateTime: () => '', kmUnit: () => '', throttle: fn => fn,
    tableScan: options.scan || (async () => { throw new Error('invalid') }),
    shopGetById: options.shop || (async id => { requests.push(id); return { id, status: 1 } }),
    menuGoods: options.goods || (async ({ shopId }) => [{ id: shopId, goodsList: [] }]), menuAds: async () => [],
    galleryThumbnailUrl: () => '', hasPendingDineOrder: () => false, retryTablePendingDineOrders: async () => true, retryPendingDineOrders() {}, dineCartKey: () => main.tableInfo.value.sessionToken || '', cartItemKey() {}, ensureCartItemIds: rows => rows, arrangeMenuCategories: rows => rows,
    console: { log() {} },
    uni: {
      $on() {}, onNetworkStatusChange() {}, stopPullDownRefresh() {},
      getStorageSync: key => storage.get(key), setStorageSync: (key, value) => storage.set(key, value),
      removeStorageSync: key => storage.delete(key), showToast: value => notices.push(value),
      navigateTo: value => navigation.push(value), scanCode: options.scanCode
    }
  })
  vm.runInContext(source + '\nglobalThis.page = { good, cart, showGoodDetailModal, handleAddToCartInModal, goods, visibleGoods, searchKeyword, clearSearch, popup, openCartPopup, isCartShow, needScan, loading, handleScanEntry, scanTableCode, initDeskMenu, toPay, uToast }', context)
  context.page.uToast.value = { show() {} }
  return { main, storage, events, notices, requests, navigation, page: context.page }
}

for (const qrCode of [
  'pages/menu/menu?scene=t%3Dnew-token',
  'pages/menu/menu?scene=t%253Dnew-token',
  'https://example.com/h5/#/pages/menu/menu?qrToken=new-token',
  't=new-token', 'new-token'
]) {
  test(`扫码内容正确解析并绑定新桌：${qrCode}`, async () => {
    const f = fixture({ scan: async token => {
      assert.equal(token, 'new-token')
      return table(2)
    } })
    assert.equal(await f.page.handleScanEntry({ qrCode }), true)
    assert.equal(f.main.tableInfo.value.tableId, 2)
  })
}

test('点单页允许识别小程序码，优先读取 path 并加载对应菜单', async () => {
  const f = fixture({
    scanCode: ({ scanType, success }) => {
      if (!scanType || scanType.includes('wxCode')) {
        success({ scanType: 'WX_CODE', path: 'pages/menu/menu?scene=t%3Dnew-token', result: 'opaque-result' })
      }
    },
    scan: async token => { assert.equal(token, 'new-token'); return table(2) }
  })
  await f.page.scanTableCode()
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(f.main.tableInfo.value.tableId, 2)
  assert.deepEqual(f.requests, [2])
})

test('首页允许识别只有 path 的小程序码并传递到点单页', () => {
  const homeSource = fs.readFileSync(path.join(__dirname, '../pages/index/index.vue'), 'utf8')
    .match(/<script setup>([\s\S]*?)<\/script>/)[1]
    .replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
  const storage = new Map(), navigation = []
  const qrPath = 'pages/menu/menu?scene=t%3Dnew-token'
  const context = vm.createContext({
    ref, computed, onShow() {}, useMainStore: () => ({ tableInfo: {} }),
    storeToRefs: () => ({ store: ref({}), isLogin: ref(false) }),
    uni: {
      scanCode: ({ scanType, success }) => {
        if (!scanType || scanType.includes('wxCode')) success({ scanType: 'WX_CODE', path: qrPath })
      },
      setStorageSync: (key, value) => storage.set(key, value),
      switchTab: value => navigation.push(value)
    }
  })
  vm.runInContext(homeSource + '\ntakein()', context)
  assert.equal(storage.get('pendingTableQrCode'), qrPath)
  assert.equal(navigation[0].url, '/pages/menu/menu')
})

test('取消扫码不打扰用户，调用失败和空结果给出提示', () => {
  const f = fixture({ scanCode: ({ fail, success }) => {
    fail({ errMsg: 'scanCode:fail cancel' })
    fail({ errMsg: 'scanCode:fail auth denied' })
    success({})
  } })
  f.page.scanTableCode()
  assert.equal(f.notices.length, 2)
  assert.match(f.notices[0].title, /相机权限/)
  assert.match(f.notices[1].title, /未识别到桌码/)
})

test('缓存旧桌时，无效新桌码阻止加载旧菜单和进入结算', async () => {
  const f = fixture()
  await f.events.load({ qrToken: 'invalid' })
  assert.equal(f.main.tableInfo.value.tableId, undefined)
  assert.equal(f.storage.has('tableInfo'), false)
  assert.equal(f.page.needScan.value, true)
  assert.equal(f.requests.length, 0)
  f.page.toPay()
  assert.equal(f.navigation.length, 0)
})

test('桌码校验网络失败不得误报二维码无效', async () => {
  const f = fixture({ scan: async () => { throw { status: 0, message: 'Network Error' } } })
  await f.page.handleScanEntry({ qrToken: 'valid-token' })
  assert.match(f.notices.at(-1).title, /网络/)
  assert.doesNotMatch(f.notices.at(-1).title, /无效|失效/)
  assert.equal(f.page.needScan.value, true)
})

test('桌码校验保留后端业务错误原因', async () => {
  const f = fixture({ scan: async () => { throw { data: { code: 1008016103, msg: '桌台已停用' } } } })
  await f.page.handleScanEntry({ qrToken: 'valid-token' })
  assert.equal(f.notices.at(-1).title, '桌台已停用')
})

test('桌码接口缺少会话时提示响应问题，不能绑定桌台', async () => {
  const f = fixture({ scan: async () => ({ tableId: 2, shopId: 2 }) })
  await f.page.handleScanEntry({ qrToken: 'valid-token' })
  assert.match(f.notices.at(-1).title, /桌台信息/)
  assert.equal(f.main.tableInfo.value.tableId, undefined)
})

test('点单页已打开时，待处理的无效扫码也清除旧菜单', async () => {
  const f = fixture()
  await f.page.initDeskMenu()
  f.storage.set('pendingTableQrCode', 'invalid')
  await f.events.show()
  assert.equal(f.main.tableInfo.value.tableId, undefined)
  assert.equal(f.page.goods.value.length, 0)
  assert.equal(f.page.needScan.value, true)
})

for (const entry of [{ qrToken: '%E0%A4%A' }, { scene: 'unrelated-scene' }, { qrToken: '' }]) {
  test(`无法解析的扫码参数不得回退旧桌：${JSON.stringify(entry)}`, async () => {
    const f = fixture()
    await f.events.load(entry)
    assert.equal(f.main.tableInfo.value.tableId, undefined)
    assert.equal(f.page.needScan.value, true)
    assert.equal(f.requests.length, 0)
  })
}

test('扫码接口无有效桌台返回时阻止使用旧桌', async () => {
  const f = fixture({ scan: async () => ({}) })
  await f.events.load({ qrToken: 'empty-response' })
  assert.equal(f.page.needScan.value, true)
  assert.equal(f.requests.length, 0)
})

test('有效桌码只加载新桌所属门店，无扫码参数仍可恢复缓存', async () => {
  const f = fixture({ scan: async () => table(2) })
  f.storage.set('pendingTableQrCode', 'older-code')
  await f.events.load({ qrToken: 'new-code' })
  assert.equal(f.main.tableInfo.value.tableId, 2)
  assert.deepEqual(f.requests, [2])
  assert.equal(f.page.needScan.value, false)
  assert.equal(f.storage.has('pendingTableQrCode'), false)
  const cached = fixture()
  await cached.events.load({})
  assert.deepEqual(cached.requests, [1])
})

test('旧菜单请求迟到不能覆盖无效扫码后的阻断状态', async () => {
  const response = deferred()
  const f = fixture({ shop: () => response.promise })
  const oldMenu = f.page.initDeskMenu()
  await f.page.handleScanEntry({ qrToken: 'invalid' })
  response.resolve({ id: 1, status: 1 })
  await oldMenu
  assert.equal(f.page.goods.value.length, 0)
  assert.equal(f.page.needScan.value, true)
})

test('连续扫描时旧桌码响应不能覆盖较新的绑定', async () => {
  const response = deferred()
  const f = fixture({ scan: token => token === 'first' ? response.promise : Promise.resolve(table(3)) })
  const first = f.page.handleScanEntry({ qrToken: 'first' })
  await f.page.handleScanEntry({ qrToken: 'second' })
  response.resolve(table(2))
  await first
  assert.equal(f.main.tableInfo.value.tableId, 3)
})

test('酒名和配料搜索保留父分类、原商品与购物车归属，清空后恢复酒单', () => {
  const f = fixture()
  const drink = { id: 8, storeName: '荆棘玫瑰', ingredients: '金酒 玫瑰' }
  f.page.goods.value = [
    { id: 10, rootId: 10, isChild: false, goodsList: [] },
    { id: 11, rootId: 10, isChild: true, goodsList: [drink] },
    { id: 20, rootId: 20, isChild: false, goodsList: [{ id: 9, storeName: '无酒精气泡' }] }
  ]
  f.page.searchKeyword.value = '金酒'
  assert.deepEqual(Array.from(f.page.visibleGoods.value, category => category.id), [10, 11])
  assert.equal(f.page.visibleGoods.value[1].goodsList[0].id, 8)
  f.page.searchKeyword.value = '不存在'
  assert.equal(f.page.visibleGoods.value.length, 0)
  f.page.clearSearch()
  assert.equal(f.page.visibleGoods.value.length, 3)
  assert.equal(f.page.goods.value[1].goodsList.length, 1)
})

test('风味可搜索且打开商品详情保留完整介绍，不借用配料作为风味', () => {
  const f = fixture()
  const product = { id: 8, storeName: '特调', storeInfo: '清爽柑橘香\n回味微苦', ingredients: '金酒、青柠', productAttr: [], productValue: { '': { price: 38 } } }
  const category = { id: 10, rootId: 10, isChild: false, goodsList: [product] }
  f.page.goods.value = [category]
  f.page.searchKeyword.value = '柑橘香'
  assert.equal(f.page.visibleGoods.value[0].goodsList[0].id, 8)
  f.page.showGoodDetailModal(category, product)
  assert.equal(f.page.good.value.storeInfo, product.storeInfo)
  assert.equal(f.page.good.value.ingredients, '金酒、青柠')
  f.page.showGoodDetailModal(category, { ...product, id: 9, storeName: '小吃', storeInfo: '' })
  assert.equal(f.page.good.value.storeInfo, '')
})

test('打开清单不会隐藏底部购物车', () => {
  const f = fixture()
  let opened = false
  f.page.popup.value = { open: () => { opened = true } }
  f.page.openCartPopup()
  assert.equal(opened, true)
  assert.equal(f.page.isCartShow.value, true)
})

test('自由备注原文进入购物车，不同备注独立成行，未填写可正常添加', () => {
  const f = fixture()
  const category = { id: 10 }
  const product = { id: 8, storeName: '测试饮品', productAttr: [{ attrName: '规格', attrValueArr: ['单杯'] }],
    productValue: { 单杯: { price: 11.5 } } }
  f.page.showGoodDetailModal(category, product)
  f.page.good.value.itemRemark = '  少冰，乳制品过敏；请分开制作  '
  f.page.handleAddToCartInModal()
  assert.equal(f.page.cart.value[0].itemRemark, '少冰，乳制品过敏；请分开制作')
  f.page.showGoodDetailModal(category, product)
  assert.equal(f.page.good.value.itemRemark, '')
  f.page.good.value.itemRemark = '常温'
  f.page.handleAddToCartInModal()
  assert.equal(f.page.cart.value.length, 2)
  f.page.showGoodDetailModal(category, product)
  f.page.handleAddToCartInModal()
  assert.equal(f.page.cart.value[2].itemRemark, '')
})


test('重新扫码换桌清除旧桌购物车，同桌重扫保留购物车', async () => {
  const f = fixture({ scan: async token => table(token === 'same' ? 1 : 2) })
  f.storage.set('session-1', [{ id: 8 }])
  assert.equal(await f.page.handleScanEntry({ qrToken: 'same' }), true)
  assert.equal(f.storage.get('session-1').length, 1)
  assert.equal(await f.page.handleScanEntry({ qrToken: 'other' }), true)
  assert.equal(f.storage.has('session-1'), false)
})

test('扫码失败清除旧桌购物车但不触及待提交请求', async () => {
  const f = fixture()
  f.storage.set('session-1', [{ id: 8 }])
  f.storage.set('dine-order-pending-requests', [{ requestId: 'original' }])
  assert.equal(await f.page.handleScanEntry({ qrToken: 'bad' }), false)
  assert.equal(f.storage.has('session-1'), false)
  assert.equal(f.storage.get('dine-order-pending-requests')[0].requestId, 'original')
})


test('有效桌台的商品请求与门店请求并行，门店失败时不展示商品', async () => {
  const shop = deferred(); let goodsCalls = 0
  const f = fixture({ shop: () => shop.promise, goods: async () => { goodsCalls++; return [{ id: 1, goodsList: [] }] } })
  const loading = f.page.initDeskMenu()
  assert.equal(goodsCalls, 1)
  shop.resolve(null); await loading
  assert.equal(f.page.goods.value.length, 0)
})


test('门店响应与桌码不一致时不得展示商品', async () => {
  const f = fixture({ shop: async () => ({ id: 99, status: 1 }) })
  await f.page.initDeskMenu()
  assert.equal(f.page.goods.value.length, 0)
  assert.match(f.notices.at(-1).title, /门店信息获取失败/)
})

test('同一桌会话刷新时保留已有菜单，不用整页加载遮罩', async () => {
  const pending = deferred()
  let calls = 0
  const f = fixture({ shop: () => ++calls === 1 ? Promise.resolve({ id: 1, status: 1 }) : pending.promise })
  await f.page.initDeskMenu()
  assert.equal(f.page.goods.value.length, 1)
  const refresh = f.page.initDeskMenu()
  assert.equal(f.page.loading.value, false)
  assert.equal(f.page.goods.value.length, 1)
  pending.resolve({ id: 1, status: 1 })
  await refresh
})

test('菜单后台刷新失败时保留已有数据并提示可能过期', async () => {
  let calls = 0
  const f = fixture({ shop: () => ++calls === 1 ? Promise.resolve({ id: 1, status: 1 }) : Promise.reject(new Error('offline')) })
  await f.page.initDeskMenu()
  await f.page.initDeskMenu()
  assert.equal(f.page.goods.value.length, 1)
  assert.match(f.notices.at(-1).title, /可能不是最新/)
})

test('同一桌会话同时触发菜单加载时不重复请求', async () => {
  const shop = deferred()
  let shopCalls = 0, goodsCalls = 0
  const f = fixture({ shop: () => { shopCalls++; return shop.promise },
    goods: async () => { goodsCalls++; return [{ id: 1, goodsList: [] }] } })
  const first = f.page.initDeskMenu()
  const second = f.page.initDeskMenu()
  assert.equal(shopCalls, 1)
  assert.equal(goodsCalls, 1)
  shop.resolve({ id: 1, status: 1 })
  await Promise.all([first, second])
  assert.equal(f.page.goods.value.length, 1)
})
