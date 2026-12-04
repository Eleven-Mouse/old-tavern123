const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const source = fs.readFileSync(path.join(__dirname, '../utils/order-updates.js'), 'utf8')
  .replace(/^import[^\n]*\n/m, '').replace('export function', 'function')
const flush = async () => { for (let i = 0; i < 8; i++) await Promise.resolve() }

function harness() {
  let credential = 'member-one', refreshed = 0, tick, retry, now = 100000
  const sockets = [], networks = new Set()
  class Socket {
    constructor(options) { this.url = options.url; sockets.push(this) }
    onOpen(fn) { this.open = fn } onMessage(fn) { this.message = fn }
    onClose(fn) { this.closed = fn } onError(fn) { this.error = fn }
    close() { this.closes = (this.closes || 0) + 1; this.closed?.() }
  }
  const context = vm.createContext({ VUE_APP_API_URL: 'https://example.test/app-api', Date: { now: () => now },
    uni: { connectSocket: options => new Socket(options), onNetworkStatusChange: fn => networks.add(fn), offNetworkStatusChange: fn => networks.delete(fn) },
    setInterval: fn => { tick = fn; return 1 }, clearInterval() {},
    setTimeout: fn => { retry = fn; return 1 }, clearTimeout: () => { retry = undefined } })
  const create = vm.runInContext(source + '\ncreateOrderUpdates', context)
  const sync = create({ token: () => credential, refresh: () => { refreshed++ } })
  return { sync, sockets, networks, count: () => refreshed, token: value => { credential = value },
    tick: () => tick(), retry: () => retry?.(), advance: ms => { now += ms; tick() },
    network: connected => [...networks].forEach(fn => fn({ isConnected: connected })) }
}

test('会员连接后补拉，业务消息触发更新，未知消息忽略', async () => {
  const h = harness(); h.sync.start()
  assert.match(h.sockets[0].url, /^wss:\/\/example.test\/infra\/ws\?token=/)
  h.sockets[0].open(); await flush(); assert.equal(h.count(), 1)
  h.sockets[0].message({ data: '{"type":"order-sync"}' }); await flush()
  assert.equal(h.count(), 2)
  h.sockets[0].message({ data: 'bad-json' }); h.sockets[0].message({ data: '{"type":"other"}' }); await flush()
  assert.equal(h.count(), 2); h.sync.stop()
})

test('访客不建立会员连接，网络恢复仍触发桌台凭证查询', async () => {
  const h = harness(); h.token(''); h.sync.start()
  assert.equal(h.sockets.length, 0)
  h.network(false); h.tick(); assert.equal(h.sockets.length, 0)
  h.network(true); await flush(); assert.equal(h.count(), 1); h.sync.stop()
})

test('断网时不重连，恢复补拉；旧连接及离开后的排队消息无效', async () => {
  const h = harness(); h.sync.start(); const old = h.sockets[0]
  h.network(false); h.tick(); assert.equal(h.sockets.length, 1)
  h.network(true); await flush(); assert.equal(h.sockets.length, 2)
  const count = h.count(); old.message({ data: '{"type":"order-sync"}' }); await flush()
  assert.equal(h.count(), count)
  h.sockets[1].message({ data: '{"type":"order-sync"}' }); h.sync.stop(); await flush()
  assert.equal(h.count(), count); assert.equal(h.networks.size, 0)
})

test('切换会员后重新连接；连接超时会重试且旧身份消息被忽略', async () => {
  const h = harness(); h.sync.start(); const old = h.sockets[0]
  h.token('member-two'); old.open(); await flush(); assert.equal(h.count(), 0)
  h.tick(); await flush(); assert.match(h.sockets[1].url, /member-two/)
  h.advance(10000); assert.equal(h.sockets.length, 3); h.sync.stop()
})

test('连接报错后自动重连，旧连接重复关闭不创建额外连接', () => {
  const h = harness(); h.sync.start(); const old = h.sockets[0]
  old.error(); old.closed(); h.retry()
  assert.equal(h.sockets.length, 2); h.sync.stop()
})
