const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')

function harness() {
  const calls = [], cleared = [], routes = []
  const main = { tableInfo: { tableId: 5, sessionToken: 'source-token' },
    CLEAR_TABLE_INFO() { cleared.push('table'); this.tableInfo = {} }, REMOVE_CART() { cleared.push('cart') } }
  class Fly {
    config = {}
    interceptors = { response: { use() {} } }
    request() { return new Promise(resolve => calls.push(resolve)) }
  }
  const context = { Fly, VUE_APP_API_URL: '/test', cookie: { get() {} }, logger: { debug() {} },
    useMainStore: () => main, dineCartKey: () => 'current-cart', switchTab: url => routes.push(url),
    uni: { removeStorageSync: key => cleared.push(key), showToast() {} }, handleLoginFailure() {}, isWeixin: () => false }
  const source = fs.readFileSync(path.join(__dirname, '../api/api.js'), 'utf8')
    .replace(/^import .*$/gm, '').replace('export default request', 'globalThis.api = request')
  vm.createContext(context)
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../utils/order-timing.js'), 'utf8').replace(/export /g, ''), context)
  vm.runInContext(source, context)
  return { api: context.api, main, calls, cleared, routes }
}

test('并桌旧请求迟到的失效响应不能清空目标桌凭证和购物车', async () => {
  const h = harness()
  const pending = h.api.post('/dine-order/v2/guest/submit', { tableId: 5, tableSessionToken: 'source-token' })
  h.main.tableInfo = { tableId: 7, sessionToken: 'target-token' }
  h.calls[0]({ status: 200, data: { code: 1008016108 } })
  await assert.rejects(pending)
  assert.equal(h.main.tableInfo.tableId, 7)
  assert.equal(h.cleared.length, 0)
  assert.equal(h.routes.length, 0)
})

test('原桌重新扫码取得新凭证后，旧请求不能清空同桌新会话', async () => {
  const h = harness()
  const pending = h.api.get('/dine-order/v2/table-bill', { tableId: 5, tableSessionToken: 'source-token' })
  h.main.tableInfo = { tableId: 5, sessionToken: 'new-token' }
  h.calls[0]({ status: 200, data: { code: 1008016108 } })
  await assert.rejects(pending)
  assert.equal(h.main.tableInfo.sessionToken, 'new-token')
  assert.equal(h.cleared.length, 0)
})

test('当前凭证确已失效时清理当前桌台并引导重新扫码', async () => {
  const h = harness()
  const pending = h.api.get('/dine-order/v2/table-bill', { tableId: 5, tableSessionToken: 'source-token' })
  h.calls[0]({ status: 200, data: { code: 1008016108 } })
  await assert.rejects(pending)
  assert.deepEqual(h.cleared, ['current-cart', 'table', 'cart'])
  assert.deepEqual(h.routes, ['/pages/menu/menu'])
})
