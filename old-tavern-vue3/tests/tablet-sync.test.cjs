const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(
  path.join(__dirname, '../src/views/mall/store/tablet/useTabletSync.ts'),
  'utf8'
)
const compiled = ts.transpileModule(
  source.replaceAll('import.meta.env.VITE_BASE_URL', "'http://localhost:48081'"),
  {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }
).outputText
const flush = () => new Promise((resolve) => setImmediate(resolve))

function harness() {
  let clock = 100000
  let tick
  const pending = []
  const sockets = []
  const mounts = []
  const unmounts = []
  const storage = new Map()
  class TabletStaffError extends Error {
    constructor(code, text) {
      super(text)
      this.code = code
    }
  }
  class Socket {
    static OPEN = 1
    constructor() {
      this.readyState = 0
      sockets.push(this)
    }
    send(value) {
      this.sent = value
    }
    close() {
      this.readyState = 3
      this.onclose?.({ code: 1000 })
    }
  }
  const context = {
    exports: {},
    URL,
    AbortController,
    Date: { now: () => clock },
    JSON,
    Math,
    WebSocket: Socket,
    sessionStorage: {
      getItem: (key) => storage.get(key),
      setItem: (key, value) => storage.set(key, value),
      removeItem: (key) => storage.delete(key)
    },
    window: {
      location: { origin: 'http://localhost:5186' },
      addEventListener() {},
      removeEventListener() {}
    },
    document: { visibilityState: 'visible', addEventListener() {}, removeEventListener() {} },
    setInterval: fn => { tick = fn; return 1 },
    clearInterval() {},
    setTimeout: () => 1,
    clearTimeout() {},
    require: (name) => {
      if (name === 'vue')
        return {
          ref: (value) => ({ value }),
          computed: (get) => ({
            get value() {
              return get()
            }
          }),
          onMounted: (fn) => mounts.push(fn),
          onBeforeUnmount: (fn) => unmounts.push(fn)
        }
      if (name === '@/utils/order-timing') return timingModule.exports
      return {
        TabletStaffError,
        tabletStaffOverview: (token, signal) =>
          new Promise((resolve, reject) => pending.push({ token, signal, resolve, reject }))
      }
    }
  }
  const timingModule = { exports: {} }
  vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.join(__dirname, '../src/utils/order-timing.js'), 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, { ...context, exports: timingModule.exports })
  vm.runInNewContext(compiled, context)
  const sync = context.exports.useTabletSync()
  return {
    sync,
    pending,
    sockets,
    storage,
    TabletStaffError,
    document: context.document,
    advance: ms => { clock += ms; tick() },
    mount: () => { mounts.forEach((fn) => fn()); void sync.start('staff-token') },
    unmount: () => unmounts.forEach((fn) => fn())
  }
}

test('push bursts serialize snapshot requests and keep the newest complete response', async () => {
  const h = harness()
  h.mount()
  assert.equal(h.pending.length, 1)
  void h.sync.refresh()
  void h.sync.refresh()
  assert.equal(h.pending.length, 1)
  h.pending[0].resolve({ revision: 'first', tables: [] })
  await flush()
  assert.equal(h.pending.length, 2)
  h.pending[1].resolve({ revision: 'second', tables: [] })
  await flush()
  assert.equal(h.sync.snapshot.value.revision, 'second')
})

test('temporary network errors preserve staff session and the last successful snapshot', async () => {
  const h = harness()
  h.mount()
  h.pending[0].resolve({ revision: 'good', tables: [] })
  await flush()
  const refresh = h.sync.refresh()
  h.pending[1].reject(new Error('Network Error'))
  await refresh
  assert.equal(h.sync.token.value, 'staff-token')
  assert.equal(h.storage.has('tablet-token'), false)
  assert.equal(h.sync.snapshot.value.revision, 'good')
})

test('revoked credentials clear staff session and prevent further data access', async () => {
  const h = harness()
  h.mount()
  h.pending[0].reject(new h.TabletStaffError(401, '已撤销'))
  await flush()
  assert.equal(h.sync.token.value, '')
  assert.equal(h.storage.has('tablet-token'), false)
  assert.equal(h.sync.snapshot.value, undefined)
})

test('responses from a previous staff session cannot replace the new staff snapshot', async () => {
  const h = harness()
  h.mount()
  const pairing = h.sync.start('new-token')
  await flush()
  assert.equal(h.pending[0].signal.aborted, true)
  h.pending[0].resolve({ revision: 'old-device', tables: [] })
  await flush()
  assert.equal(h.pending[1].token, 'new-token')
  h.pending[1].resolve({ revision: 'new-device', tables: [] })
  await pairing
  await flush()
  assert.equal(h.sync.snapshot.value.revision, 'new-device')
})

test('page unmount closes network resources without persisting the token', async () => {
  const h = harness()
  h.mount()
  h.unmount()
  assert.equal(h.pending[0].signal.aborted, true)
  assert.equal(h.storage.has('tablet-token'), false)
  h.pending[0].resolve({ revision: 'late', tables: [] })
  await flush()
  assert.equal(h.sync.snapshot.value, undefined)
})

test('平板推送遗漏时两秒补拉，慢请求不叠加轮询，隐藏页面不轮询', async () => {
  const h = harness(); h.mount()
  h.pending[0].resolve({ revision: 'one', tables: [] }); await flush()
  h.advance(1999); assert.equal(h.pending.length, 1)
  h.advance(1); assert.equal(h.pending.length, 2)
  h.advance(5000); assert.equal(h.pending.length, 2)
  h.pending[1].resolve({ revision: 'two', tables: [] }); await flush()
  assert.equal(h.pending.length, 2)
  h.document.visibilityState = 'hidden'; h.advance(5000)
  assert.equal(h.pending.length, 2); h.unmount()
})

test('只有生成时间变化时保留快照引用，手动刷新等待合并补拉完成', async () => {
  const h = harness(); h.mount()
  h.pending[0].resolve({ revision: 'one', generatedAt: 1, tables: [] }); await flush()
  const previous = h.sync.snapshot.value
  let finished = false
  const first = h.sync.refresh()
  const manual = h.sync.refresh().then(() => { finished = true })
  h.pending[1].resolve({ revision: 'one', generatedAt: 2, tables: [] }); await flush()
  assert.equal(h.sync.snapshot.value, previous)
  assert.equal(h.sync.snapshot.value.generatedAt, 2)
  assert.equal(finished, false)
  h.pending[2].resolve({ revision: 'two', generatedAt: 3, tables: [] })
  await Promise.all([first, manual])
  assert.equal(finished, true); assert.equal(h.sync.snapshot.value.revision, 'two'); h.unmount()
})

test('增量订单消息只合并受影响桌台，随后旧刷新信号不会再触发整页快照请求', async () => {
  const h = harness(); h.mount()
  h.pending[0].resolve({ revision: 'one', generatedAt: 1, tables: [{ id: 7, orders: [] }] }); await flush()
  h.sockets[0].onmessage({ data: JSON.stringify({ type: 'tablet-order-sync', eventId: 'event-1', order: {
    id: 97, tableId: 7, orderState: 20, dineModel: 2, version: 1, items: [{ id: 3, batchId: 28, title: '测试酒', number: 1 }]
  } }) })
  assert.equal(h.sync.snapshot.value.tables[0].orders[0].id, 97)
  assert.equal(h.sync.snapshot.value.tables[0].orders[0].items[0].batchState, 20)
  h.sockets[0].onmessage({ data: JSON.stringify({ type: 'tablet-refresh', eventId: 'event-1' }) })
  assert.equal(h.pending.length, 1); h.unmount()
})

test('推送更新后迟到的旧快照不能覆盖新进度，刷新等待补拉结束', async () => {
  const h = harness(); h.mount()
  const view = version => ({ tables: [{ id: 7, orders: [{ id: 97, stateVersion: version, items: [] }] }] })
  h.pending[0].resolve(view(1)); await flush()
  let finished = false
  const action = h.sync.refresh().then(() => { finished = true })
  h.sockets[0].onmessage({ data: JSON.stringify({ type: 'tablet-order-sync', eventId: 'new-progress',
    order: { id: 97, tableId: 7, version: 2, orderState: 30, items: [] } }) })
  h.pending[1].resolve(view(1)); await flush()
  assert.equal(h.sync.snapshot.value.tables[0].orders[0].stateVersion, 2)
  assert.equal(finished, false)
  assert.equal(h.pending.length, 3)
  h.pending[2].resolve(view(2)); await action
  assert.equal(finished, true); h.unmount()
})
