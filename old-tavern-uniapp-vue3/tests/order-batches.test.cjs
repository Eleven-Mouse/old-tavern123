const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const source = file => fs.readFileSync(path.join(__dirname, '..', file), 'utf8')
function receipt(bill) {
  const context = vm.createContext({ ref, computed, defineProps: () => ({ bill }), defineEmits() {}, formatDateTime: x => x })
  vm.runInContext(source('utils/table-bill.js').replace(/export /g, ''), context)
  const script = source('components/table-receipt/table-receipt.vue').match(/<script setup>([\s\S]*?)<\/script>/)[1]
    .replace(/import[^\n]+\n/g, '')
  vm.runInContext(script + '\nglobalThis.page = { records, billItems, batchSummary, billState }', context)
  return context.page
}
const item = (id, number) => ({ id, title: '红酒', spec: '标准', unitPrice: 20, number, lineAmount: number * 20, remark: '少冰' })
test('首批已上桌、新加批次自动待制作，酒水只汇总一次且保留各自进度', () => {
  const bill = { orders: [{ orderNo: 'one-order', state: 20, paid: false, items: [item(1, 2), item(2, 1)] }],
    batches: [{ batchId: 1, batchNo: 0, orderNo: 'one-order', state: 50, items: [item(1, 2)] },
      { batchId: 2, batchNo: 1, orderNo: 'one-order', state: 20, items: [item(2, 1)] }] }
  const page = receipt(bill)
  assert.equal(page.records.value.length, 2)
  assert.equal(page.billItems.value.length, 1)
  assert.equal(page.billItems.value[0].number, 3)
  assert.equal(page.billItems.value[0].lineAmount, '60.00')
  assert.match(page.billItems.value[0].progress, /已上桌 2/)
  assert.match(page.billItems.value[0].progress, /待制作 1/)
  assert.equal(page.batchSummary(bill.batches[1]), '红酒 ×1')
})
test('旧账单继续展示原订单，已取消批次有明确状态', () => {
  const page = receipt({ orders: [{ orderNo: 'legacy', state: 50, paid: false, items: [item(1, 2)] }], batches: [] })
  assert.equal(page.records.value[0].orderNo, 'legacy')
  assert.equal(page.billState({ state: -10 }), '已取消')
  const cancelled = { batchId: 1, batchNo: 0, state: -10, items: [], submittedItems: [item(1, 2)] }
  const active = { batchId: 2, batchNo: 1, state: 20, items: [item(2, 1)] }
  const history = receipt({ orders: [], batches: [cancelled, active] })
  assert.equal(history.batchSummary(cancelled), '红酒 ×2')
  assert.equal(history.billItems.value[0].number, 1)

})
test('新版提交和查询使用独立端点，原接口封装继续存在', async () => {
  const calls = []
  const api = { post: (...args) => { calls.push(args); return Promise.resolve({ orderId: 'same', batchId: 2 }) },
    get: (...args) => { calls.push(args); return Promise.resolve({ bill: { orders: [{ orderNo: 'same' }] }, batches: [{ batchId: 2 }] }) } }
  const context = vm.createContext({ api })
  vm.runInContext(source('api/order.js').replace(/import[^\n]+\n/g, '').replace(/export /g, '') + '\nglobalThis.client = { dineOrderV2Submit, dineOrderV2GuestSubmit, dineTableBillV2, dineOrderSubmit }', context)
  await context.client.dineOrderV2Submit({ requestId: 'member-one' })
  await context.client.dineOrderV2GuestSubmit({ requestId: 'guest-one' })
  const result = await context.client.dineTableBillV2({ tableId: 5 })
  await context.client.dineOrderSubmit({ requestId: 'legacy-one' })
  assert.equal(calls[0][0], '/dine-order/v2/submit')
  assert.equal(calls[1][0], '/dine-order/v2/guest/submit')
  assert.equal(calls[2][0], '/dine-order/v2/table-bill')
  assert.equal(calls[3][0], '/dine-order/submit')
  assert.equal(result.orders.length, 1)
  assert.equal(result.batches.length, 1)
})
