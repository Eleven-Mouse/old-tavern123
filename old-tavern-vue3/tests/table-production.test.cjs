const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')

const root = path.join(__dirname, '../src/views/mall/store/tablet')
function moduleFrom(file, imports, globals = {}) {
  const code = ts.transpileModule(fs.readFileSync(path.join(root, file), 'utf8'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText
  const exports = {}
  vm.runInNewContext(code, { exports, require: name => imports[name], ...globals })
  return exports
}
class TabletStaffError extends Error { constructor(code, message) { super(message); this.code = code } }
const context = (tableId = 1, overrides = {}) => ({ requestedTableId: tableId, tableId, tableCode: 'A01', businessSessionId: 50,
  contextRevision: 'a'.repeat(64), pending: 6, making: 4, disabledReason: '', lines: [], ...overrides })
const tick = () => new Promise(resolve => setImmediate(resolve))
function harness() {
  const store = new Map(), sent = [], messages = [], cleanups = []
  let resultReads = 0, contextReads = 0
  let broken = false, contextLoader = async (_, tableId) => context(tableId), known = null
  const storage = { setItem: (k, v) => store.set(k, v), getItem: k => store.get(k), removeItem: k => store.delete(k) }
  const options = { selectedId: vue.ref(), staffToken: vue.ref('employee-token'), staffUserId: vue.ref(7), staffBusy: vue.ref(false),
    connected: vue.ref(true), error: vue.ref(''), lastUpdated: vue.ref(1), pending: vue.ref(), hasOtherPending: () => false,
    matchesSnapshot: () => true,
    storageKey: () => 'test:7:bulk', refresh: async () => {}, expire: () => { options.staffToken.value = '' },
    message: { success: text => messages.push(text), warning: text => messages.push(text), error: text => messages.push(text) } }
  const api = moduleFrom('useTableProduction.ts', {
    vue: { ...vue, onBeforeUnmount: fn => cleanups.push(fn) },
    '@/api/mall/store/tablet/staff': { TabletStaffError },
    '@/api/mall/store/tablet/tableProduction': {
      tableProductionContext: (...args) => { contextReads++; return contextLoader(...args) },
      tableProductionResult: async () => { resultReads++; return known },
      tableProductionBulk: async (token, tableId, data) => {
        sent.push(JSON.parse(JSON.stringify({ token, tableId, data })))
        if (broken) throw Error('响应丢失')
        return { requestId: data.requestId, action: data.action, tableId, tableCode: 'A01', businessSessionId: 50, operatorId: 7, quantity: 4 }
      }
    }
  }, { localStorage: storage, AbortController, crypto: { randomUUID: () => 'request-unique' } })
  const scope = vue.effectScope()
  const service = scope.run(() => api.useTableProduction(options))
  return { options, service, sent, store, messages, storage,
    resultReads: () => resultReads, contextReads: () => contextReads,
    fail: () => { broken = true }, recover: () => { broken = false },
    loader: fn => { contextLoader = fn }, known: value => { known = value },
    select: async (tableId = 1) => { options.selectedId.value = tableId; await tick() },
    dispose: () => { cleanups.forEach(fn => fn()); scope.stop() } }
}

test('整桌动作使用当前范围且无数量弹框，原请求先持久化', async () => {
  const h = harness(); await h.select()
  await h.service.submit('READY')
  assert.equal(h.sent.length, 1)
  assert.equal(h.sent[0].data.businessSessionId, 50)
  assert.equal(h.sent[0].data.contextRevision, 'a'.repeat(64))
  assert.equal(h.sent[0].token, 'employee-token')
  assert.equal(h.store.size, 0)
  assert.match(h.messages[0], /已出品 4 份/)
  h.dispose()
})

test('首次出品直接提交，成功后只补拉一次制作范围；核实重试才查原结果', async () => {
  const h = harness(); await h.select()
  assert.equal(h.contextReads(), 1)
  h.options.refresh = async () => { h.options.lastUpdated.value++ }
  await h.service.submit('READY')
  await tick()
  assert.equal(h.resultReads(), 0)
  assert.equal(h.contextReads(), 2)
  h.fail(); await h.service.submit('READY')
  assert.equal(h.resultReads(), 0)
  h.recover(); await h.service.retry()
  assert.equal(h.resultReads(), 1)
  h.dispose()
})

test('出品成功提示不等待慢快照，刷新完成前阻止再次出品并只读取一次新范围', async () => {
  const h = harness(); await h.select()
  let completeRefresh
  h.options.refresh = () => new Promise(resolve => { completeRefresh = resolve })
  const action = h.service.submit('READY')
  await tick()
  assert.ok(h.messages.some(text => text.includes('已出品 4 份')))
  assert.equal(h.options.staffBusy.value, false)
  assert.equal(h.service.syncing.value, true)
  assert.equal(h.contextReads(), 2, '操作后的制作范围应与慢快照并行读取')
  await h.service.submit('READY')
  assert.equal(h.sent.length, 1)
  h.options.lastUpdated.value++
  assert.equal(h.contextReads(), 2)
  completeRefresh()
  await action
  await tick()
  assert.equal(h.contextReads(), 2)
  h.dispose()
})

test('响应丢失与双击不会产生新编号，重试使用原内容', async () => {
  const h = harness(); await h.select(); h.fail()
  await h.service.submit('READY'); await h.service.submit('START')
  assert.equal(h.sent.length, 1)
  assert.equal(h.store.size, 1)
  h.recover(); await h.service.retry()
  assert.deepEqual(h.sent[1], h.sent[0])
  assert.equal(h.options.pending.value, undefined)
  h.dispose()
})

test('查询到原成功结果后不重新出品，刷新失败仍保留成功事实', async () => {
  const h = harness(); await h.select(); h.fail(); await h.service.submit('READY')
  h.known({ requestId: 'request-unique', action: 'READY', tableId: 1, tableCode: 'A01', businessSessionId: 50, operatorId: 7, quantity: 4 })
  h.options.refresh = async () => { throw Error('快照不可用') }
  await h.service.retry()
  await tick()
  assert.equal(h.sent.length, 1)
  assert.equal(h.store.size, 0)
  assert.equal(h.options.pending.value, undefined)
  assert.ok(h.messages.some(text => text.includes('已出品 4 份')))
  assert.ok(h.messages.some(text => text.includes('数据同步失败')))
  assert.equal(h.service.disabled.value, true)
  h.dispose()
})

test('离线、其他待核实请求或存储失败均不发送整桌操作', async () => {
  const h = harness(); await h.select()
  h.options.hasOtherPending = () => true; await h.service.submit('READY')
  h.options.hasOtherPending = () => false; h.options.connected.value = false; await h.service.submit('READY')
  h.options.connected.value = true; await tick()
  h.storage.setItem = () => { throw Error('存储不可用') }; await h.service.submit('READY')
  assert.equal(h.sent.length, 0)
  assert.equal(h.options.pending.value, undefined)
  h.dispose()
})

test('原结果内容或员工不匹配时保留待核实请求，不重发或清除', async () => {
  const h = harness(); await h.select(); h.fail(); await h.service.submit('READY')
  h.known({ requestId: 'request-unique', action: 'START', tableId: 1, businessSessionId: 50, operatorId: 7, quantity: 4 })
  await h.service.retry()
  assert.equal(h.sent.length, 1)
  assert.equal(h.store.size, 1)
  assert.ok(h.options.pending.value)
  h.dispose()
})

test('切桌后迟到的范围响应不能覆盖新桌，加载期间禁止写入', async () => {
  const h = harness(); let resolveFirst
  h.loader((_, tableId) => tableId === 1 ? new Promise(resolve => { resolveFirst = resolve }) : Promise.resolve(context(tableId)))
  await h.select(1); assert.equal(h.service.disabled.value, true)
  await h.select(2); resolveFirst(context(1)); await tick()
  assert.equal(h.service.context.value.tableId, 2)
  await h.service.submit('READY'); assert.equal(h.sent[0].tableId, 2)
  h.dispose()
})

test('制作范围版本与可见商品快照不一致时先同步，不允许混用后提交', async () => {
  const h = harness(); let refreshed = 0
  h.options.matchesSnapshot = () => false
  h.options.refresh = async () => { refreshed++ }
  await h.select(); await h.service.submit('READY')
  assert.equal(h.sent.length, 0)
  assert.equal(h.service.context.value, undefined)
  assert.equal(refreshed, 1)
  assert.match(h.service.contextError.value, /正在同步/)
  h.dispose()
})

test('持久请求按环境与员工隔离；无法确定环境的旧请求保留并阻止静默迁移', () => {
  const persistent = new Map(), legacy = new Map([['old-key', JSON.stringify({ orderId: 10, data: { requestId: 'old-request', expectedVersion: 1 } })]])
  const storage = map => ({ getItem: k => map.get(k), setItem: (k, v) => map.set(k, v), removeItem: k => map.delete(k) })
  const api = moduleFrom('productionRequestStorage.ts', {}, { localStorage: storage(persistent), sessionStorage: storage(legacy) })
  const key = api.productionStorageKey('environment-a', 7, 'item')
  assert.notEqual(key, api.productionStorageKey('environment-b', 7, 'item'))
  assert.notEqual(key, api.productionStorageKey('environment-a', 8, 'item'))
  assert.throws(() => api.restoreProductionRequest(key, 'old-key'), /核对原环境和结果/)
  assert.equal(legacy.has('old-key'), true)
  assert.equal(persistent.has(key), false)
  persistent.set(key, JSON.stringify({ orderId: 10, data: { requestId: 'scoped-request' } }))
  assert.equal(api.restoreProductionRequest(key).data.requestId, 'scoped-request')
  persistent.set(key, '{bad-json')
  assert.throws(() => api.restoreProductionRequest(key))
})

test('同桌后台同步保留制作面板，失败保留内容并禁止提交', async () => {
  const h = harness(); await h.select()
  const previous = h.service.context.value
  let reject
  h.loader(() => new Promise((_, failure) => { reject = failure }))
  h.options.lastUpdated.value++
  assert.equal(h.service.context.value, previous)
  assert.equal(h.service.loading.value, false)
  reject(Error('network')); await tick()
  assert.equal(h.service.context.value, previous)
  assert.equal(h.service.disabled.value, true)
  h.dispose()
})

test('制作范围比快照慢时仍锁定按钮，版本不一致最多补拉一次', async () => {
  const h = harness(); await h.select()
  let completeScope
  h.loader(() => new Promise(resolve => { completeScope = resolve }))
  const action = h.service.submit('START'); await tick()
  assert.equal(h.service.syncing.value, true)
  assert.equal(h.service.disabled.value, true)
  h.options.matchesSnapshot = () => false
  h.loader(async () => context())
  completeScope(context()); await action
  await tick()
  assert.equal(h.contextReads(), 3)
  assert.equal(h.service.disabled.value, true)
  assert.match(h.service.contextError.value, /正在同步/)
  h.dispose()
})

test('同桌连续同步合并查询，不反复取消慢范围请求；切桌仍取消', async () => {
  const h = harness(); await h.select()
  let completeScope, signal
  h.loader((_, tableId, abortSignal) => new Promise(resolve => { completeScope = resolve; signal = abortSignal }))
  h.options.lastUpdated.value++
  h.options.lastUpdated.value++
  h.options.lastUpdated.value++
  assert.equal(h.contextReads(), 2)
  assert.equal(signal.aborted, false)
  h.loader(async (_, tableId) => context(tableId))
  completeScope(context()); await tick()
  assert.equal(h.contextReads(), 3)
  assert.equal(h.service.disabled.value, false)
  h.options.lastUpdated.value++
  await h.select(2)
  assert.equal(h.service.context.value.tableId, 2)
  h.dispose()
})

test('后台更新保留部分出品选择与数量，超出最新可出品数量时拒绝提交', async () => {
  const line = { itemId: 10, eligible: true, making: 4 }
  const props = vue.reactive({ context: context(1, { lines: [line] }), disabled: false })
  const script = fs.readFileSync(path.join(root, 'TableProductionActions.vue'), 'utf8')
    .match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
    .replace(/^import[^\n]*\n/gm, '')
  const code = ts.transpileModule(script, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const sandbox = { ...vue, defineProps: () => props, defineEmits: () => (...args) => sent.push(args) }
  const sent = [], scope = vue.effectScope()
  scope.run(() => vm.runInNewContext(code + '\nglobalThis.view = { open, selectedItem, quantity, draftChanged, complete }', sandbox))
  const view = sandbox.view
  view.open.value = true; view.selectedItem.value = 10; await vue.nextTick(); view.quantity.value = 3
  props.context = context(1, { contextRevision: 'b'.repeat(64), lines: [{ ...line, making: 2 }] }); await vue.nextTick()
  assert.equal(view.open.value, true); assert.equal(view.selectedItem.value, 10); assert.equal(view.quantity.value, 3)
  assert.equal(view.draftChanged.value, true); view.complete(); assert.equal(sent.length, 0)
  view.quantity.value = 2; view.complete(); assert.equal(sent.length, 1); assert.equal(sent[0][2], 2)
  props.context = context(2); await vue.nextTick()
  assert.equal(view.selectedItem.value, undefined); assert.equal(view.quantity.value, 1); scope.stop()
})
