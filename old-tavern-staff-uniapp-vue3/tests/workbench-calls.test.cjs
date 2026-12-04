const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const source = fs.readFileSync(path.join(__dirname, '../pages/workbench/index.vue'), 'utf8')
  .match(/<script setup>([\s\S]*?)<\/script>/)[1].replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')

function harness() {
  let queryFailure = false, operate = true, url = ''
  const calls = [], saved = [{ id: 1, tableId: 5, tableCode: 'A05', orderNo: '19800000000000001', claimed: false, claimedByMe: false }]
  const context = vm.createContext({ ref, computed, ...require('./table-work-helper.cjs'), onLoad() {}, onShow() {}, onHide() {}, onUnload() {}, onPullDownRefresh() {},
    createStaffSync: options => ({ start() {}, stop() {}, refresh: () => options.load({ isCurrent: () => true }) }),
    staffSecureWebSocketUrl: () => 'ws://mock', staffTableList: async () => [{ tableId: 5 }],
    staffOrderPermissions: async () => ({ create: true, operate }),
    staffPaymentAssistance: async () => { if (queryFailure) throw new Error('offline'); return saved.map(task => ({ ...task })) },
    staffClaimPaymentAssistance: async id => { calls.push(id); saved[0].claimed = true; saved[0].claimedByMe = true },
    uni: { stopPullDownRefresh() {}, navigateTo: value => { url = value.url } }
  })
  vm.runInContext(source + '\nglobalThis.page={paymentTasks,tables,permissions,syncState,loadTables,claimTask,openTask}',context)
  const page = context.page; page.syncState.value.stale = false
  return { page, calls, saved, url: () => url, fail: () => { queryFailure = true }, readonly: () => { operate = false } }
}

test('呼叫从持久查询恢复，重复刷新替换列表，迟到的无效读取不覆盖当前列表', async () => {
  const h = harness(); const load = () => h.page.loadTables({ isCurrent: () => true })
  await load(); await load(); assert.equal(h.page.paymentTasks.value.length, 1)
  h.saved.push({ id: 2, tableId: 6 }); await h.page.loadTables({ isCurrent: () => false })
  assert.equal(h.page.paymentTasks.value.length, 1)
  await load(); assert.equal(h.page.paymentTasks.value.length, 2)
})

test('接待后不移除待结账呼叫，查看订单携带对应桌台', async () => {
  const h = harness(); await h.page.loadTables({ isCurrent: () => true })
  await h.page.claimTask(h.page.paymentTasks.value[0]); assert.deepEqual(h.calls, [1])
  assert.equal(h.page.paymentTasks.value.length, 1); assert.equal(h.page.paymentTasks.value[0].claimedByMe, true)
  h.page.openTask(h.page.paymentTasks.value[0]); assert.match(h.url(), /tableId=5&tableCode=A05$/)
})

test('只读角色或过期数据不发起接待，读取失败保留上次列表', async () => {
  const h = harness(); h.readonly(); await h.page.loadTables({ isCurrent: () => true })
  await h.page.claimTask(h.page.paymentTasks.value[0]); assert.equal(h.calls.length, 0)
  h.page.permissions.value.operate = true; h.page.syncState.value.stale = true
  await h.page.claimTask(h.page.paymentTasks.value[0]); assert.equal(h.calls.length, 0)
  h.fail(); await h.page.loadTables({ isCurrent: () => true }); assert.equal(h.page.paymentTasks.value.length, 1)
})
