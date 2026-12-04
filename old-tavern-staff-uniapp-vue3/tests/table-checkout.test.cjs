const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')

test('整桌线下付款只显示一份总额和收款码，并用全部订单版本一次确认', async () => {
  const calls = [], preview = { settleable: true, payableAmount: '45.00', orders: [{ id: 10, expectedVersion: 2 }, { id: 11, expectedVersion: 2 }] }
  const overviewPayload = () => ({
    permissions: { settle: true },
    bill: { orders: [], quantity: 0 },
    orders: [10, 11].map(orderId => ({ orderId, orderState: 60, tableSettlementPending: true, onlinePaymentPending: false, items: [], preview: null, paymentCode: '["order-code-a","order-code-b"]' })),
    tablePayment: { preview, code: '["merchant-code","alt-code"]', codeFailed: false }
  })
  const source = fs.readFileSync(path.join(__dirname, '../pages/order/detail.vue'), 'utf8')
    .match(/<script setup>([\s\S]*?)<\/script>/)[1].replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
  const imageSource = fs.readFileSync(path.join(__dirname, '../utils/image.js'), 'utf8')
    .replace(/export function/g, 'function')
  const context = vm.createContext({ process: { env: { NODE_ENV: 'production' } },
    ref, computed, onLoad() {}, onShow() {}, onHide() {}, onUnload() {},
    createStaffSync: () => ({ refresh: async () => {}, start() {}, stop() {} }), staffSecureWebSocketUrl: () => '',
    staffTableBill: async () => ({ orders: [], quantity: 0 }),
    staffTableOverview: async () => overviewPayload(),
    staffConfirmTableOffline: async (...args) => calls.push(args),
    uni: { showModal: options => options.success({ confirm: true }), showToast() {} }
  })
  vm.runInContext(imageSource + '\n' + source + '\nglobalThis.page = { tableId, syncState, readAll, tablePayment, orders, settleWholeTable }', context)
  const page = context.page
  page.tableId.value = '5'; page.syncState.value.stale = false
  await page.readAll({ isCurrent: () => true })
  assert.equal(page.tablePayment.value.preview.payableAmount, '45.00')
  assert.deepEqual([...page.tablePayment.value.codes], ['merchant-code', 'alt-code'])
  assert.equal(page.tablePayment.value.codeIndex, 0)
  assert.ok(page.orders.value.every(order => order.preview === null))
  // 回归：逐笔订单收款码必须落在 codes 字段（usableCodes 读取 codes，历史上曾错写为 paymentCodes 导致永远无法加载）
  assert.deepEqual([...page.orders.value[0].codes], ['order-code-a', 'order-code-b'])
  // 回归：轮询刷新不得重置用户正在查看的码序号（历史上每次刷新重建对象导致切换后被弹回第一张）
  page.orders.value[0].codeIndex = 1
  page.tablePayment.value.codeIndex = 1
  await page.readAll({ isCurrent: () => true })
  assert.equal(page.orders.value[0].codeIndex, 1)
  assert.equal(page.tablePayment.value.codeIndex, 1)
  await page.settleWholeTable()
  assert.equal(calls.length, 1)
  assert.equal(calls[0][0], '5')
  assert.equal(calls[0][1].expectedVersions[10], 2)
  assert.equal(calls[0][1].expectedVersions[11], 2)
})
