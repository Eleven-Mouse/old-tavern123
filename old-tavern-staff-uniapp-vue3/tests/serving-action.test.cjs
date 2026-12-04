const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const source = fs.readFileSync(path.join(__dirname, '../pages/order/detail.vue'), 'utf8')
const code = source.slice(source.indexOf('const pendingServeKey ='), source.indexOf('const reopenCheckout ='))
const context = { businessSessionId: 23, contextRevision: 'a'.repeat(64), waitingToServe: 3 }
function harness({ current = context, fail = false, fresh = true, refresh = async () => {} } = {}) {
  const calls = [], toasts = [], loading = { value: false }, postWriteSyncing = { value: false }, pendingServe = { value: null }, store = {}
  let refreshes = 0, broken = fail, staff = 7
  const api = vm.runInNewContext(code + '\n;({ serveTable, retryPendingServe })', {
    loading, postWriteSyncing, pendingServe, tableId: { value: 5 }, waitingToServeCount: { value: 3 }, requireFresh: () => fresh && !postWriteSyncing.value, requestId: () => 'stable-request',
    staffTableServingContext: async () => current,
    staffServeTable: async (id, data) => { calls.push({ id, ...JSON.parse(JSON.stringify(data)) }); if (broken) throw Error('lost') },
    staffServeItem: async (id, data) => { calls.push({ id, ...JSON.parse(JSON.stringify(data)) }); if (broken) throw Error('lost') },
    staffBatchStateIdempotent: async (id, batchId, data) => { calls.push({ id, batchId, ...JSON.parse(JSON.stringify(data)) }); if (broken) throw Error('lost') },
    loadAll: async () => { refreshes++; await refresh() },
    uni: { getStorageSync: key => key === 'staffUserId' ? staff : store[key], setStorageSync: (key, value) => { store[key] = value }, removeStorageSync: key => { delete store[key] },
      showToast: x => toasts.push(x.title) }
  })
  return { ...api, calls, toasts, loading, pendingServe, store, switchStaff: value => { staff = value }, recover: () => { broken = false }, refreshes: () => refreshes }
}
test('点击一次提交一个整桌请求并绑定营业会话与范围版本', async () => {
  const h = harness(); await h.serveTable()
  assert.deepEqual(h.calls, [{ id: 5, businessSessionId: 23, contextRevision: context.contextRevision, requestId: 'stable-request' }])
  assert.equal(h.refreshes(), 1); assert.equal(h.loading.value, false); assert.equal(h.pendingServe.value, null)
})

test('上桌写入成功立即提示，慢刷新期间继续锁定操作，刷新失败不误报写入结果未知', async () => {
  let rejectRefresh
  let reads = 0
  const h = harness({ refresh: () => ++reads === 1 ? new Promise((_, reject) => { rejectRefresh = reject }) : Promise.resolve() })
  const action = h.serveTable()
  await new Promise(resolve => setImmediate(resolve))
  const confirmedBeforeRefresh = h.toasts.includes('上桌已确认')
  assert.equal(h.loading.value, false)
  await h.serveTable()
  assert.equal(h.calls.length, 1)
  rejectRefresh(Error('刷新失败'))
  await action
  assert.equal(confirmedBeforeRefresh, true)
  assert.equal(h.pendingServe.value, null)
  assert.equal(h.loading.value, false)
  assert.ok(!h.toasts.some(text => text.includes('结果未确认')))
})
test('过期版本或数据不新鲜不提交', async () => {
  for (const options of [{ current: { ...context, waitingToServe: 4 } }, { fresh: false }]) {
    const h = harness(options); await h.serveTable(); assert.equal(h.calls.length, 0)
  }
})
test('响应丢失后保留原请求，显式重试使用相同编号并阻止新提交', async () => {
  const h = harness({ fail: true }); await h.serveTable()
  assert.equal(h.calls.length, 1); assert.equal(h.refreshes(), 1); assert.ok(h.pendingServe.value)
  await h.serveTable(); assert.equal(h.calls.length, 1)
  h.recover(); await h.retryPendingServe()
  assert.equal(h.calls.length, 2); assert.deepEqual(h.calls[1], h.calls[0]); assert.equal(h.pendingServe.value, null)
})

test('员工切换后不能以新身份重试旧员工请求', async () => {
  const h = harness({ fail: true }); await h.serveTable()
  h.switchStaff(8); h.recover(); await h.retryPendingServe()
  assert.equal(h.calls.length, 1); assert.ok(h.store['pending-serving:7:5'])
  assert.equal(h.pendingServe.value, null)
})

test('旧版未确认请求仍可使用原编号核对', async () => {
  const h = harness({ fail: true })
  h.pendingServe.value = { ownerId: 7, tableId: 5, kind: 'batch', orderId: 12, batchId: 30, request: { targetState: 20, expectedVersion: 7, requestId: 'stable-request' } }
  await h.retryPendingServe()
  assert.equal(h.calls.length, 1); assert.ok(h.pendingServe.value)
  h.recover(); await h.retryPendingServe()
  assert.equal(h.calls.length, 2); assert.deepEqual(h.calls[1], h.calls[0]); assert.equal(h.pendingServe.value, null)
})
