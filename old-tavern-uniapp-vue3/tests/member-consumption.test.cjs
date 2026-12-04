const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const source = fs.readFileSync(path.join(__dirname, '../pages/mine/mine.vue'), 'utf8')
const script = source.match(/<script setup>([\s\S]*?)<\/script>/)[1]
  .replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
function page(request) {
  const member = ref({ id: 7 })
  const context = vm.createContext({ ref, computed, watch() {}, onLoad() {}, onShow() {},
    useMainStore: () => ({ member, isLogin: ref(true) }), storeToRefs: value => value,
    memberConsumptionPage: request })
  vm.runInContext(script + '\nglobalThis.page = { loadConsumption, consumptionRecords, consumptionTotal, consumptionPage, consumptionLoading, consumptionError }', context)
  return { ...context.page, member }
}
test('消费记录失败显示错误，原页可重试；成功后清除错误并推进分页', async () => {
  let fail = true
  const requested = []
  const p = page(async query => {
    requested.push(query.pageNo)
    if (fail) throw new Error('服务不可用')
    return { list: [{ order: { orderId: 1 } }], total: 1 }
  })
  await p.loadConsumption(true)
  assert.ok(p.consumptionError.value)
  assert.equal(p.consumptionLoading.value, false)
  assert.equal(p.consumptionPage.value, 1)
  fail = false
  await p.loadConsumption(true)
  assert.deepEqual(requested, [1, 1])
  assert.equal(p.consumptionError.value, '')
  assert.equal(p.consumptionRecords.value.length, 1)
  assert.equal(p.consumptionPage.value, 2)
})
test('加载更多失败保留已加载记录，不跳过失败页', async () => {
  let count = 0
  const p = page(async () => {
    if (++count > 1) throw new Error('断网')
    return { list: [{ order: { orderId: 1 } }], total: 8 }
  })
  await p.loadConsumption(true)
  await p.loadConsumption(false)
  assert.equal(p.consumptionRecords.value.length, 1)
  assert.equal(p.consumptionPage.value, 2)
  assert.ok(p.consumptionError.value)
})
test('旧账号请求迟到失败不污染当前账号错误提示', async () => {
  let reject
  const p = page(() => new Promise((_, r) => { reject = r }))
  const pending = p.loadConsumption(true)
  p.member.value = { id: 8 }
  reject(new Error('旧账号请求失败'))
  await pending
  assert.equal(p.consumptionError.value, '')
})
test('真实接口毫秒时间戳与字符串日期均显示为可读日期', () => {
  const util = fs.readFileSync(path.join(__dirname, '../utils/util.js'), 'utf8')
  const start = util.indexOf('export function formatDateTime(')
  const end = util.indexOf('export function formatLocation(', start)
  const context = vm.createContext({ ref, computed, watch() {}, onLoad() {}, onShow() {},
    useMainStore: () => ({ member: ref({}), isLogin: ref(false) }), storeToRefs: value => value })
  vm.runInContext(util.slice(start, end).replace('export ', '') + script + '\nglobalThis.format = formatMemberTime', context)
  const date = new Date(2026, 9, 23, 14, 0, 0)
  assert.equal(context.format(date.getTime()), '2026-10-23 14:00:00')
  assert.equal(context.format('2026-10-23T14:00:00'), '2026-10-23 14:00:00')
})
