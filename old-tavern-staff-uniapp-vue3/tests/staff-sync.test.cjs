const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const source = fs.readFileSync(path.join(__dirname, '../utils/staff-sync.js'), 'utf8')
  .replace('export function', 'function')
  .replace(/^import[^\n]*\n/gm, '')
const flush = async () => { for (let i = 0; i < 8; i++) await Promise.resolve() }

function harness() {
  let now = 100000, timerId = 0, credential = 'staff-one', state, view
  const timers = new Map(), sockets = [], requests = [], network = new Set(), expired = []
  class Socket {
    constructor() { sockets.push(this); this.sent = []; this.closes = 0 }
    onOpen(fn) { this.open = fn } onClose(fn) { this.closed = fn }
    onError(fn) { this.error = fn } onMessage(fn) { this.message = fn }
    close() { this.closes++; this.closed?.() }
    send(data) { this.sent.push(data) }
  }
  const uni = { getStorageSync: () => credential, connectSocket: () => new Socket(),
    onNetworkStatusChange: fn => network.add(fn), offNetworkStatusChange: fn => network.delete(fn) }
  const addTimer = (fn, delay, interval = false) => { const id = ++timerId; timers.set(id, { fn, at: now + delay, delay, interval }); return id }
  const context = vm.createContext({ uni, Date: { now: () => now },
    handleSessionExpired: message => { expired.push(message) },
    setTimeout: (fn, delay) => addTimer(fn, delay), clearTimeout: id => timers.delete(id),
    setInterval: (fn, delay) => addTimer(fn, delay, true), clearInterval: id => timers.delete(id) })
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../utils/order-timing.js'), 'utf8').replace(/export /g, ''), context)
  const create = vm.runInContext(source + '\ncreateStaffSync', context)
  let handled = false
  const sync = create({ url: () => 'ws://mock-staff', onState: value => { state = value },
    onIdentityChange: () => { view = undefined },
    onMessage: () => handled,
    load: ({ isCurrent }) => new Promise((resolve, reject) => requests.push({ isCurrent, reject, resolve: data => { if (isCurrent()) view = data; resolve() } })) })
  const advance = async ms => {
    const end = now + ms
    for (;;) {
      const next = [...timers].filter(([, t]) => t.at <= end).sort((a, b) => a[1].at - b[1].at)[0]
      if (!next) break
      const [id, timer] = next; now = timer.at
      if (timer.interval) timer.at += timer.delay; else timers.delete(id)
      timer.fn(); await flush()
    }
    now = end; await flush()
  }
  return { sync, requests, sockets, timers, network, uni, advance, expired,
    state: () => state, view: () => view, credential: value => { credential = value },
    online: value => [...network].forEach(fn => fn({ isConnected: value })), handled: value => { handled = value } }
}

test('进入页面即补拉；重复消息合并刷新，旧快照不会晚到覆盖新快照', async () => {
  const h = harness(); h.sync.start(); h.sync.start(); assert.equal(h.requests.length, 1)
  h.sockets[0].open()
  h.sockets[0].message({ data: 'pong' })
  for (let i = 0; i < 20; i++) h.sockets[0].message({ data: '{"type":"order-sync"}' })
  assert.equal(h.requests.length, 1)
  h.requests[0].resolve('first'); await flush(); assert.equal(h.requests.length, 2)
  h.requests[1].resolve('latest'); await flush(); assert.equal(h.view(), 'latest'); assert.equal(h.state().stale, false)
  h.sync.stop()
})

test('断线后自动重连，重连打开后补拉，旧连接消息和重复关闭不制造多次重连', async () => {
  const h = harness(); h.sync.start(); h.requests[0].resolve('initial'); await flush()
  const old = h.sockets[0]; old.error(); old.closed(); await h.advance(1000)
  assert.equal(h.sockets.length, 2)
  old.open(); old.message({ data: '{"type":"table-sync"}' }); assert.equal(h.requests.length, 1)
  h.sockets[1].open(); h.sockets[1].message({ data: 'pong' }); assert.equal(h.requests.length, 2)
  h.requests[1].resolve('recovered'); await flush(); assert.equal(h.view(), 'recovered'); h.sync.stop()
})

test('令牌放入消息体认证，心跳失联后重连', async () => {
  const h = harness(); h.sync.start(); h.requests[0].resolve('initial'); await flush(); h.sockets[0].open()
  assert.deepEqual(JSON.parse(h.sockets[0].sent[0].data), { type: 'ping', token: 'staff-one' })
  h.sockets[0].message({ data: 'pong' }); h.requests[1].resolve('opened'); await flush(); await h.advance(1000)
  await h.advance(30000)
  assert.equal(h.sockets.length, 1)
  await h.advance(2000); assert.equal(h.sockets.length, 2); h.sync.stop()
})

test('断网不反复请求，恢复后重新拉取持久呼叫与订单', async () => {
  const h = harness(); h.sync.start(); h.online(false)
  h.requests[0].resolve('late-offline'); await flush(); assert.equal(h.view(), undefined)
  await h.advance(30000); assert.equal(h.requests.length, 1); assert.equal(h.state().stale, true)
  h.online(true); assert.equal(h.requests.length, 2)
  h.requests[1].resolve('includes-missed-calls'); await flush(); assert.equal(h.view(), 'includes-missed-calls'); h.sync.stop()
})

test('没有任何推送时仍定期补拉；失败保留数据并显示过期，下一次成功恢复', async () => {
  const h = harness(); h.sync.start(); h.requests[0].resolve('last-known'); await flush()
  await h.advance(2000); assert.equal(h.requests.length, 2)
  h.requests[1].reject(new Error('network')); await flush()
  assert.equal(h.view(), 'last-known'); assert.equal(h.state().stale, true); assert.match(h.state().error, /同步失败/)
  await h.advance(2000); h.requests[2].resolve('current'); await flush(); assert.equal(h.state().stale, false); h.sync.stop()
})

test('离开页面释放Socket、轮询和网络监听，未完成请求不能覆盖返回后的页面', async () => {
  const h = harness(); h.sync.start(); const old = h.sockets[0]
  h.sync.stop(); assert.equal(h.network.size, 0); assert.equal(h.timers.size, 0); assert.equal(old.closes, 1)
  h.sync.start(); h.requests[1].resolve('new-visit'); await flush()
  h.requests[0].resolve('old-visit'); await flush(); assert.equal(h.view(), 'new-visit')
  h.sync.stop(); h.sync.stop(); assert.equal(h.timers.size, 0)
})

test('员工身份变化后清除旧视图，旧身份请求不能回填或继续发起连接', async () => {
  const h = harness(); h.sync.start(); h.requests[0].resolve('staff-one-data'); await flush()
  const pending = h.sync.refresh(); h.credential('staff-two'); await h.advance(1000)
  h.requests[1].resolve('old-staff-late'); await pending
  assert.equal(h.view(), undefined); assert.equal(h.timers.size, 0); assert.match(h.state().error, /登录已变化/)
  assert.equal(h.expired.length, 0)
  h.sync.start(); h.requests[2].resolve('staff-two-data'); await flush(); assert.equal(h.view(), 'staff-two-data'); h.sync.stop()
})

test('认证失效时停止同步并清除旧视图，并触发统一登出', async () => {
  const h = harness(); h.sync.start(); h.requests[0].resolve('previous'); await flush()
  h.sockets[0].open(); h.sockets[0].closed({ code: 1008 })
  assert.equal(h.view(), undefined); assert.equal(h.timers.size, 0)
  assert.match(h.state().error, /失效|撤销/)
  assert.equal(h.expired.length, 1)
})

test('无登录不连接；坏消息不更新页面；连接一直打不开也会重试', async () => {
  const h = harness(); h.credential(''); h.sync.start(); assert.equal(h.sockets.length, 0)
  h.credential('staff-one'); h.sync.start(); h.requests[0].resolve('data'); await flush()
  h.sockets[0].message({ data: 'not-json' }); h.sockets[0].message({ data: '{"type":"unknown"}' })
  assert.equal(h.requests.length, 1)
  await h.advance(12000); assert.equal(h.sockets.length, 2); h.sync.stop()
})

test('HTTP迟迟未返回时超过30秒将旧数据标为过期', async () => {
  const h = harness(); h.sync.start(); h.requests[0].resolve('known'); await flush()
  await h.advance(31000)
  assert.equal(h.view(), 'known'); assert.equal(h.state().stale, true); assert.match(h.state().error, /数据暂未更新/)
  h.requests[1].resolve('fresh'); await flush(); assert.equal(h.state().stale, false); h.sync.stop()
})

test('页面已合并增量时不请求完整桌台快照，未合并仍保留刷新兜底', async () => {
  const h = harness(); h.sync.start(); h.requests[0].resolve('known'); await flush(); h.sockets[0].open()
  h.sockets[0].message({ data: 'pong' }); h.requests[1].resolve('opened'); await flush()
  h.handled(true); h.sockets[0].message({ data: '{"type":"order-sync"}' }); await flush()
  assert.equal(h.requests.length, 2)
  h.handled(false); h.sockets[0].message({ data: '{"type":"order-sync"}' }); assert.equal(h.requests.length, 3)
  h.requests[2].resolve('fallback'); await flush(); h.sync.stop()
})

test('旧连接心跳的迟到失败回调不能关闭新连接', async () => {
  const h = harness(); h.sync.start(); h.requests[0].resolve('known'); await flush(); h.sockets[0].open()
  h.sockets[0].message({ data: 'pong' }); h.requests[1].resolve('opened'); await flush(); await h.advance(1000)
  const oldPing = h.sockets[0].sent[0]; h.sockets[0].error(); await h.advance(1000)
  const fresh = h.sockets[1]; fresh.open(); fresh.message({ data: 'pong' }); oldPing.fail()
  assert.equal(fresh.closes, 0); assert.equal(h.state().connected, true); h.sync.stop()
})
