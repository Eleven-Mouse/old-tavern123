const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const helper = fs
  .readFileSync(path.join(__dirname, '../utils/product-options.js'), 'utf8')
  .replace('export const', 'const')
const productOptions = vm.runInNewContext(helper + '\nproductOptions')

function load(file, names, overrides = {}) {
  const script = fs
    .readFileSync(path.join(__dirname, '../pages', file + '.vue'), 'utf8')
    .match(/<script setup>([\s\S]*?)<\/script>/)[1]
    .replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
  const context = vm.createContext({
    ref,
    computed,
    ...require('./table-work-helper.cjs'),
    productOptions,
    onLoad() {},
    onShow() {},
    onHide() {},
    onUnload() {},
    onPullDownRefresh() {},
    staffSecureWebSocketUrl: () => '',
    createStaffSync: () => ({ start() {}, stop() {}, refresh: async () => {} }),
    ...overrides
  })
  vm.runInContext(script + '\nglobalThis.page={' + names + '}', context)
  return context.page
}

test('桌台状态、区域和搜索可组合，不把制作中桌台算作空桌', () => {
  const page = load(
    'workbench/index',
    'tables,tableKeyword,tableFilter,activeArea,visibleTables,tableFilters'
  )
  page.tables.value = [
    { tableId: 1, tableCode: 'A01', areaName: '大厅', status: 0 },
    { tableId: 2, tableCode: 'A02', areaName: '大厅', status: 3 },
    { tableId: 3, tableCode: 'B01', areaName: '露台', status: 5 },
    { tableId: 4, tableCode: 'B02', areaName: '露台', status: 0 }
  ]
  assert.equal(page.tableFilters.value.find((item) => item.key === 'IDLE').value, 2)
  page.tableFilter.value = 'IDLE'
  page.activeArea.value = '露台'
  page.tableKeyword.value = 'b'
  assert.deepEqual(
    Array.from(page.visibleTables.value, (table) => table.tableId),
    [4]
  )
  page.tableFilter.value = 'SETTLE'
  assert.deepEqual(
    Array.from(page.visibleTables.value, (table) => table.tableId),
    [3]
  )
})

test('有权限且数据有效时空桌直达点单；无权限或数据过期不误开单', () => {
  const routes = []
  const page = load('workbench/index', 'permissions,syncState,openTable', {
    uni: { navigateTo: (value) => routes.push(value.url), showToast() {} }
  })
  const table = { tableId: 5, tableCode: 'A05' }
  page.openTable(table)
  assert.equal(routes.length, 0)
  page.syncState.value.stale = false
  page.openTable(table)
  assert.equal(routes.length, 0)
  page.permissions.value.create = true
  page.openTable(table)
  assert.match(routes[0], /create\?tableId=5$/)
  page.openTable({ ...table, currentOrderId: 101 })
  assert.match(routes[1], /detail\?tableId=5&tableCode=A05$/)
})

test('商品搜索和分类组合，起价仅使用可售SKU，零元饮品不丢失', () => {
  const page = load(
    'order/create',
    'goods,filteredGoods,productKeyword,selectedCategory,priceLabel,canSelectProduct'
  )
  const item = {
    id: 1,
    storeName: '青柠苏打',
    productValue: {
      unavailable: { price: 1, stock: 0 },
      normal: { price: 26, stock: 3 },
      large: { price: 36, stock: 3 }
    }
  }
  page.goods.value = [
    { id: 1, goodsList: [item] },
    { id: 2, goodsList: [{ ...item, storeName: '精酿' }] }
  ]
  page.productKeyword.value = '青柠'
  assert.equal(page.filteredGoods.value.length, 1)
  page.selectedCategory.value = '2'
  assert.equal(page.filteredGoods.value.length, 0)
  assert.equal(page.priceLabel(item), '¥26.00 起')
  const free = { productValue: { standard: { price: 0, stock: 1 } } }
  assert.equal(page.priceLabel(free), '¥0.00')
  assert.equal(page.canSelectProduct(free), true)
  assert.equal(page.canSelectProduct({ productValue: { standard: { price: 1, stock: 0 } } }), false)
})

test('调整菜单取消或打开期间数据过期均不改单；退菜免确认直达执行', async () => {
  let selection = -1,
    staleOnOpen = false,
    calls = []
  const storage = new Map([['staffUserId', 1]])
  const page = load('order/detail', 'permissions,syncState,itemActions,tableId', {
    uni: {
      getStorageSync: key => storage.get(key),
      setStorageSync: (key, value) => storage.set(key, value),
      removeStorageSync: key => storage.delete(key),
      showActionSheet: (options) => {
        if (staleOnOpen) page.syncState.value.stale = true
        options.success({ tapIndex: selection })
      },
      showToast() {}
    },
    staffProductionItemOp: async (id, data) => calls.push({ id, data })
  })
  page.permissions.value.operate = true
  page.tableId.value = '5'
  page.syncState.value.stale = false
  const order = { orderId: 8, orderState: 20 },
    item = { itemId: 2, title: '饮品', number: 1 }
  await page.itemActions(order, item)
  assert.equal(calls.length, 0)
  selection = 4
  staleOnOpen = true
  await page.itemActions(order, item)
  assert.equal(calls.length, 0)
  staleOnOpen = false
  page.syncState.value.stale = false
  await page.itemActions(order, item)
  assert.equal(calls.length, 1)
  assert.equal(calls[0].data.op, 'REFUND')
  assert.equal(calls[0].data.reason, undefined, '免确认下原因不再强制')
})

test('验券通过桌台选订单，换桌清除旧订单；待核对登记保持原请求与状态', async () => {
  const sent = []
  const page = load(
    'voucher/check',
    'platformOptions,platformIndex,voucherTables,voucherOrders,voucherOrderIndex,orderId,voucherCode,amount,selectVoucherTable,selectVoucherOrder,check',
    {
      staffTableOrderSnapshot: async (id) => ({
        orders:
          id === 1
            ? [
                { orderId: 101, orderNo: 'A' },
                { orderId: 102, orderNo: 'B' }
              ]
            : []
      }),
      registerVoucher: async (data) => {
        sent.push(data)
        return { status: 'REGISTERED', recordId: 5, message: '已登记，未抵扣' }
      },
      staffVoucherHistory: async () => [],
      uni: { showToast() {}, getStorageSync() { return 1 }, setStorageSync() {}, removeStorageSync() {} }
    }
  )
  page.voucherTables.value = [
    { tableId: 1, tableCode: 'A01' },
    { tableId: 2, tableCode: 'A02' }
  ]
  page.platformOptions.value = [{ name: '请选择', platform: '' }, { name: '美团', platform: 'meituan' }]
  page.platformIndex.value = 1
  page.voucherCode.value = 'MT123'
  page.amount.value = '20'
  await page.selectVoucherTable({ detail: { value: 1 } })
  assert.equal(page.orderId.value, '')
  page.selectVoucherOrder({ detail: { value: 2 } })
  assert.equal(page.orderId.value, '102')
  await page.check()
  assert.equal(sent.length, 1)
  assert.equal(sent[0].orderId, 102)
  assert.equal(sent[0].amount, 20)
  await page.selectVoucherTable({ detail: { value: 2 } })
  assert.equal(page.orderId.value, '')
  await page.check()
  assert.equal(sent.length, 1)
})
