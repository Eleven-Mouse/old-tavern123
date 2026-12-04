const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const path = require('node:path')
const { ref, watch, reactive, nextTick } = require('../../yshop-drink-vue3/node_modules/vue')

function page(overrides = {}) {
  const main = reactive({ isLogin: true, member: { id: 7 } })
  let show, hide
  const source = fs.readFileSync(path.join(__dirname, '../pages-user/mine/lottery.vue'), 'utf8')
    .match(/<script setup>([\s\S]*?)<\/script>/)[1]
    .replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
  const scope = vm.createContext({ ref, watch, useMainStore: () => main,
    onShow: fn => { show = fn }, onHide: fn => { hide = fn }, onUnload() {},
    setInterval: () => 1, clearInterval() {}, uni: { navigateTo() {}, showToast() {} },
    consumptionLotteryPage: async () => ({ list: [], total: 0 }), consumptionLotteryDraw: async () => ({}), ...overrides })
  vm.runInContext(source + '\nglobalThis.page = { records, loading, error, drawing, load, draw, remaining, label }', scope)
  return { ...scope.page, main, show: () => show(), hide: () => hide() }
}

test('抽奖记录读取失败后可以重试，并使用服务端剩余时间', async () => {
  let fail = true
  const p = page({ consumptionLotteryPage: async () => {
    if (fail) throw new Error('offline')
    return { list: [{ id: 1, status: 'PENDING', remainingMillis: 60000 }], total: 1 }
  } })
  await p.load(true)
  assert.match(p.error.value, /失败/)
  fail = false; await p.load(true)
  assert.equal(p.records.value.length, 1)
  assert.ok(p.remaining(p.records.value[0]) > 59000)
  assert.equal(p.label(p.records.value[0]), '待抽奖')
})

test('并发点击只发送一次，切换会员后忽略迟到结果', async () => {
  let calls = 0, complete
  const p = page({ consumptionLotteryDraw: () => { calls++; return new Promise(resolve => { complete = resolve }) } })
  const item = { id: 1, status: 'PENDING', remainingMillis: 60000, receivedAt: Date.now() }
  const first = p.draw(item); await p.draw(item)
  assert.equal(calls, 1)
  p.main.member = { id: 8 }; await nextTick()
  complete({ status: 'WON', prizeAmount: '8.88' }); await first
  assert.equal(item.status, 'PENDING')
})
