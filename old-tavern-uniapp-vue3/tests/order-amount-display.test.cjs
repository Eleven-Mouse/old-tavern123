const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')

test('制作中展示预估、结账前等待服务端金额，零元结账和历史实付正确展示', () => {
  const source = fs.readFileSync(path.join(__dirname, '../pages-order/orders/detail.vue'), 'utf8')
    .match(/<script setup>([\s\S]*?)<\/script>/)[1]
    .replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
  const context = vm.createContext({ ref, computed, createOrderUpdates: () => ({ start() {}, stop() {} }), DINE_ONLINE_PAYMENT_ENABLED: false, onLoad() {}, onShow() {}, onHide() {}, onUnload() {}, useMainStore: () => ({}) })
  vm.runInContext(source + '\nglobalThis.page = { order, checkoutPayable, dinePayable }', context)
  const page = context.page
  page.order.value = { orderState: 30, payPrice: 154, paid: 0 }
  assert.equal(page.dinePayable.value, '154.00')
  page.order.value.orderState = 50
  assert.equal(page.dinePayable.value, '--')
  page.checkoutPayable.value = 0
  assert.equal(page.dinePayable.value, '0.00')
  page.checkoutPayable.value = null
  page.order.value = { orderState: 70, payPrice: 120, paid: 1 }
  assert.equal(page.dinePayable.value, '120.00')
})
