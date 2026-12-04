const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/store/tablet/production.vue'), 'utf8')
const block = source.slice(source.indexOf('const staffToken ='), source.indexOf('const selectedId ='))
const code = ts.transpileModule(block + '\n;({ staffToken, staffUsername, staffPassword, pendingProduction, pendingBulk, loginStaff, logoutStaff, produceItem, retryProduction })', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
function harness({ permission = true, failure = false, failCode = 0 } = {}) {
  const store = new Map(), sent = [], revoked = [], messages = []
  let broken = failure
  class TabletStaffError extends Error { constructor(code, message) { super(message); this.code = code } }
  const storage = { getItem: k => store.get(k), setItem: (k, v) => store.set(k, v), removeItem: k => store.delete(k) }
  const ctx = { ref: value => ({ value }), computed: fn => ({ get value() { return fn() } }), watch() {}, token: { value: '' }, selectedId: { value: 1 }, connected: { value: true }, error: { value: '' },
    productionEnvironment: 'test', productionStorageKey: (_, user, kind) => `test:${user}:${kind}`,
    restoreProductionRequest: (key, legacy) => { const saved = store.get(key) || store.get(legacy); return saved ? JSON.parse(saved) : undefined },
    snapshot: { value: { tables: [{ orders: [{ id: 10, stateVersion: 3 }] }] } },
    pending: item => item.number - item.making - item.ready, refresh: async () => {},
    message: { success: x => messages.push(x), warning: x => messages.push(x), error: x => messages.push(x) },
    TabletStaffError, tabletStaffLogin: async () => ({ accessToken: 'staff-token', userId: 7 }),
    tabletStaffPermissions: async () => ({ production: permission, viewAll: true }), tabletStaffLogout: async token => revoked.push(token),
    start: async value => { ctx.token.value = value }, logout: () => { ctx.token.value = '' },
    tabletStaffProduce: async (token, id, data) => { sent.push(JSON.parse(JSON.stringify({ token, id, data }))); if (failCode) throw new TabletStaffError(failCode, 'denied'); if (broken) throw Error('lost') },
    tabletConfirmBatch: async (token, id, batchId, data) => { sent.push(JSON.parse(JSON.stringify({ token, id, batchId, data }))); if (broken) throw Error('lost') },
    tabletConfirmOrder: async (token, id, data) => { sent.push(JSON.parse(JSON.stringify({ token, id, data }))); if (broken) throw Error('lost') },
    ElMessageBox: { prompt: async () => ({ value: '1' }) }, crypto: { randomUUID: () => 'request-1' },
    sessionStorage: storage, localStorage: storage
  }
  const api = vm.runInNewContext(code, ctx)
  return { ...api, token: ctx.token, sent, revoked, messages, store, recover: () => { broken = false } }
}
async function login(h) { h.staffUsername.value = 'maker'; h.staffPassword.value = 'secret'; await h.loginStaff() }
test('无出品权限的员工不能在平板启用身份', async () => {
  const h = harness({ permission: false }); await login(h)
  assert.equal(h.staffToken.value, ''); assert.deepEqual(h.revoked, ['staff-token']); assert.equal(h.staffPassword.value, '')
})
test('出品请求的登录失效或权限撤销会关闭员工会话', async () => {
  for (const failCode of [401, 403]) {
    const h = harness({ failCode }); await login(h)
    await h.produceItem({ id: 10, stateVersion: 3 }, { id: 20, title: '酒', number: 2, making: 1, ready: 0 }, 'READY')
    assert.equal(h.staffToken.value, ''); assert.equal(h.token.value, '')
    assert.ok(h.store.has('test:7:item'))
  }
})
test('出品请求使用员工凭据，丢失响应后重用原请求', async () => {
  const h = harness({ failure: true }); await login(h)
  await h.produceItem({ id: 10, stateVersion: 3 }, { id: 20, title: '酒', number: 2, making: 1, ready: 0 }, 'READY')
  assert.equal(h.sent.length, 1); assert.equal(h.sent[0].token, 'staff-token')
  assert.ok(h.pendingProduction.value); h.recover(); await h.retryProduction()
  assert.equal(h.sent.length, 2); assert.deepEqual(h.sent[1], h.sent[0]); assert.equal(h.pendingProduction.value, undefined)
  await h.logoutStaff(); assert.equal(h.staffToken.value, ''); assert.deepEqual(h.revoked, ['staff-token'])
})
test('新点单由服务端自动接单，出品屏不再提供人工确认入口', () => {
  assert.doesNotMatch(source, /确认本次点单|tabletConfirmBatch|tabletConfirmOrder|const confirmBatch/)
})
test('存在待核实整桌请求时不能提交部分出品', async () => {
  const h = harness(); await login(h)
  h.pendingBulk.value = { tableId: 1, data: { requestId: 'bulk-unknown' } }
  await h.produceItem({ id: 10, stateVersion: 3 }, { id: 20, title: '酒', number: 2, making: 1, ready: 0 }, 'READY')
  assert.equal(h.sent.length, 0)
})
