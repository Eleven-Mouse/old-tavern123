const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')

const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
const previewData = () => ({
  table: { tableId: 5, tableCode: 'A05', status: 2 },
  orders: [
    { id: 101, orderId: 9001, orderState: 20, totalPrice: '50.00', payPrice: '45.00', stateVersion: 3, items: [{ id: 1, batchId: 7, title: 'Old Fashioned', spec: '大杯,常规', number: 2, price: '35.00', making: 1, ready: 1, served: 1 }] },
    { id: 102, orderId: 9002, orderState: 60, totalPrice: '20.00', payPrice: '20.00', stateVersion: 5, items: [] }
  ]
})
const singleOrderPreview = (tableId = 5, stateVersion = 3, orderId = 201) => ({
  businessSessionId: tableId * 100,
  table: { tableId, tableCode: tableId === 5 ? 'A05' : 'B01', status: 2 },
  orders: [
    { id: orderId, orderId: 9101, orderState: 20, totalPrice: '70.00', payPrice: '70.00', stateVersion, items: [
      { id: 11, batchId: 7, title: 'Old Fashioned', spec: '大杯,常规', number: 2, price: '35.00', making: 2, ready: 1, served: 1 },
      { id: 12, batchId: 7, title: 'Gin Tonic', spec: '小杯,常规', number: 1, price: '30.00', making: 1, ready: 0, served: 0 }
    ] }
  ]
})
const byTable = (source, target) => async (tableId) => (Number(tableId) === 5 ? source : target)
const allTables = () => [
  { tableId: 5, tableCode: 'A05', status: 2, areaName: '吧台' },
  { tableId: 6, tableCode: 'A06', status: 0, areaName: '吧台' },
  { tableId: 7, tableCode: 'B01', status: 3, areaName: '卡座' },
  { tableId: 8, tableCode: 'B02', status: 0, areaName: '' }
]

function harness(overrides = {}) {
  const sent = [], modals = [], toasts = [], backs = [], routes = [], storage = new Map([['staffUserId', 1], ['staffAccessToken', 'staff-token']])
  const source = fs.readFileSync(path.join(__dirname, '../pages/order/table-op.vue'), 'utf8')
    .match(/<script setup>([\s\S]*?)<\/script>/)[1].replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
  const context = {
    ref, computed,
    onLoad: () => {},
    setTimeout: () => {},
    uni: {
      getStorageSync: key => storage.get(key),
      setStorageSync: (key, value) => storage.set(key, structuredClone(value)),
      removeStorageSync: key => storage.delete(key),
      showToast: value => toasts.push(value.title),
      showModal: options => modals.push(options),
      navigateBack: () => backs.push(true),
      navigateTo: r => routes.push(r.url),
      redirectTo: r => routes.push(r.url)
    },
    staffTableOperationPreview: overrides.preview || (async () => previewData()),
    staffTableList: overrides.tables || (async () => allTables()),
    staffTableOperation: overrides.operate || (async data => { sent.push({ name: 'operate', data: JSON.parse(JSON.stringify(data)) }); return {} }),
    staffTableMergeRelease: overrides.mergeRelease || (async data => { sent.push({ name: 'merge-release', data: JSON.parse(JSON.stringify(data)) }); return 202 }),
    staffTableClear: overrides.clear || (async data => { sent.push({ name: 'clear', data: JSON.parse(JSON.stringify(data)) }); return {} })
  }
  vm.runInNewContext(source + '\nglobalThis.page = { tableId, tableCode, preview, previewError, action, targets, targetIndex, targetPreview, allocations, reason, loading, submitting, loadPreview, startChange, selectTarget, confirmChange, startMerge, selectMergeTarget, confirmMerge, startSplit, setMove, setServed, confirmSplit, startClear, targetTable, targetOptions, mergeable, splitReady, splitItems, moveOf, servedOf, pendingOperation, retryOperation }', context)
  const page = context.page
  page.tableId.value = '5'
  page.tableCode.value = 'A05'
  return { page, sent, modals, toasts, backs, routes, storage }
}
const confirmModal = () => ({ confirm: true })
const cancelModal = () => ({ confirm: false })

test('并桌被业务校验拒绝时保留服务端具体原因，不覆盖成桌台已变化', async () => {
  const message = '订单营业会话不一致，请刷新后重试'
  const h = harness({ preview: byTable(singleOrderPreview(5), singleOrderPreview(7, 9, 202)),
    mergeRelease: async () => { throw Object.assign(new Error(message), { code: 400 }) } })
  await h.page.loadPreview(); await h.page.startMerge(); await h.page.selectMergeTarget({ detail: { value: 1 } })
  h.page.reason.value = '客人并桌'
  const merging = h.page.confirmMerge(); await new Promise(setImmediate)
  h.modals.at(-1).success(confirmModal()); await merging
  assert.equal(h.toasts.at(-1), message)
  assert.equal(h.page.pendingOperation.value, null)
  assert.equal(h.routes.length, 0)
  assert.equal(h.page.preview.value.orders.length, 1)
})

test('进入页面加载桌台预览，展示订单与出品进度；失败给出可重试提示', async () => {
  const { page, toasts } = harness()
  await page.loadPreview()
  assert.equal(page.preview.value.orders.length, 2)
  assert.equal(page.preview.value.orders[0].items[0].ready, 1)
  assert.equal(page.previewError.value, '')
  const failing = harness({ preview: async () => { throw new Error('boom') } })
  await failing.page.loadPreview()
  assert.equal(failing.page.preview.value, null)
  assert.match(failing.page.previewError.value, /暂不可用/)
  assert.deepEqual(toasts, [])
})

test('换桌只列出非本桌的空台；没有空台时提示且不进入面板', async () => {
  const { page, toasts } = harness()
  await page.loadPreview(); await page.startChange()
  assert.equal(page.action.value, 'change')
  assert.deepEqual(page.targets.value.map(t => t.tableId), [6, 8])
  const noTarget = harness({ tables: async () => [{ tableId: 5, tableCode: 'A05', status: 2 }] })
  await noTarget.page.loadPreview(); await noTarget.page.startChange()
  assert.equal(noTarget.page.action.value, '')
  assert.match(noTarget.toasts.at(-1), /暂无可用空桌/)
})

test('换桌提交 CHANGE payload：expectedVersions 取预览订单版本，含必填原因与 requestId', async () => {
  const { page, sent, modals } = harness()
  await page.loadPreview(); await page.startChange()
  page.selectTarget({ detail: { value: 1 } })
  assert.equal(page.targetTable.value.tableCode, 'A06')
  page.reason.value = '顾客要求换位置'
  page.confirmChange(); await Promise.resolve(); await Promise.resolve()
  assert.equal(modals.length, 1); assert.match(modals[0].title, /A06/)
  modals.at(-1).success(confirmModal())
  await new Promise(setImmediate)
  assert.equal(sent.length, 1)
  const payload = sent[0].data
  assert.equal(payload.action, 'CHANGE')
  assert.equal(payload.sourceTableId, 5)
  assert.equal(payload.targetTableId, 6)
  assert.deepEqual(payload.expectedVersions, { 101: 3, 102: 5 })
  assert.equal(payload.reason, '顾客要求换位置')
  assert.ok(payload.requestId)
  assert.equal(page.submitting.value, false)
})

test('确认弹窗取消或未填原因时不发请求；服务端拒绝后可重试不锁死', async () => {
  const gate = deferred()
  let calls = 0
  const { page, sent, modals } = harness({ operate: () => gate.promise.then(() => { calls++; throw Object.assign(new Error('目标桌已被占用'), { code: 409 }) }) })
  await page.loadPreview(); await page.startChange()
  page.selectTarget({ detail: { value: 1 } })
  page.confirmChange(); await Promise.resolve(); await Promise.resolve()
  assert.equal(page.submitting.value, false, '未填原因直接返回')
  page.reason.value = '换到窗边'
  const first = page.confirmChange(); await Promise.resolve(); await Promise.resolve()
  modals.at(-1).success(cancelModal())
  await first
  assert.equal(sent.length, 0)
  const second = page.confirmChange(); await Promise.resolve(); await Promise.resolve()
  modals.at(-1).success(confirmModal())
  gate.resolve(); await second.catch(() => {}); await new Promise(setImmediate)
  assert.equal(calls, 1)
  assert.equal(page.submitting.value, false, '服务端 409 后仍可重试')
})

test('清台经确认后提交 tableId；取消不调用', async () => {
  const { page, sent, modals } = harness()
  page.preview.value = { table: { status: 6 }, orders: [], businessSessionId: 100 }
  const first = page.startClear(); await Promise.resolve(); await Promise.resolve()
  modals.at(-1).success(cancelModal())
  await first
  assert.equal(sent.length, 0)
  const second = page.startClear(); await Promise.resolve(); await Promise.resolve()
  assert.match(modals.at(-1).content, /未结订单/)
  modals.at(-1).success(confirmModal())
  await second; await new Promise(setImmediate)
  assert.equal(sent[0].data.tableId, 5)
  assert.equal(sent[0].data.expectedSessionId, 100)
  assert.ok(sent[0].data.requestId)
  assert.equal(page.submitting.value, false)
})

test('清台响应丢失保留原会话和编号，未知结果禁止重做且拒绝切换员工重试', async () => {
  const requests = []
  let broken = true
  const { page, modals, storage } = harness({ clear: async data => {
    requests.push(JSON.parse(JSON.stringify(data)))
    if (broken) throw new Error('响应丢失')
  } })
  page.preview.value = { table: { status: 6 }, orders: [], businessSessionId: 100 }
  const first = page.startClear(); await Promise.resolve(); await Promise.resolve()
  modals.at(-1).success(confirmModal()); await first
  assert.ok(page.pendingOperation.value)
  await page.startClear()
  assert.equal(requests.length, 1)
  storage.set('staffUserId', 2); await page.retryOperation()
  assert.equal(requests.length, 1)
  storage.set('staffUserId', 1); broken = false; await page.retryOperation()
  assert.deepEqual(requests[1], requests[0])
  assert.equal(page.pendingOperation.value, null)
})

test('清台确认弹窗期间切换员工，不以新账号提交旧操作', async () => {
  const { page, modals, sent, storage } = harness()
  page.preview.value = { table: { status: 6 }, orders: [], businessSessionId: 100 }
  const first = page.startClear(); await Promise.resolve(); await Promise.resolve()
  storage.set('staffUserId', 2); storage.set('staffAccessToken', 'another-token')
  modals.at(-1).success(confirmModal()); await first
  assert.equal(sent.length, 0)
  assert.equal(page.pendingOperation.value, null)
})

test('并桌只列在用桌并预览双方订单，双方各一笔才可提交', async () => {
  const { page, sent } = harness({ preview: byTable(singleOrderPreview(5), singleOrderPreview(7, 8)) })
  await page.loadPreview(); await page.startMerge()
  assert.equal(page.action.value, 'merge')
  assert.deepEqual(page.targets.value.map(t => t.tableId), [7])
  assert.equal(page.mergeable.value, false, '未选目标桌不可提交')
  await page.selectMergeTarget({ detail: { value: 1 } })
  assert.equal(page.targetTable.value.tableCode, 'B01')
  assert.equal(page.targetPreview.value.orders[0].stateVersion, 8)
  assert.equal(page.mergeable.value, true)
  const badTarget = harness({ preview: byTable(singleOrderPreview(5), { table: {}, orders: [] }) })
  await badTarget.page.loadPreview(); await badTarget.page.startMerge()
  await badTarget.page.selectMergeTarget({ detail: { value: 1 } })
  assert.equal(badTarget.page.mergeable.value, false, '目标桌无订单不可并桌')
})

test('并桌提交 MERGE payload：expectedVersions 合并双方最新版本，含原因与 requestId', async () => {
  const { page, sent, modals } = harness({ preview: byTable(singleOrderPreview(5, 3), singleOrderPreview(7, 9, 202)) })
  await page.loadPreview(); await page.startMerge()
  await page.selectMergeTarget({ detail: { value: 1 } })
  page.reason.value = '两桌客人是一起的'
  const merging = page.confirmMerge(); await new Promise(setImmediate)
  assert.equal(modals.length, 1); assert.match(modals[0].title, /B01/)
  modals.at(-1).success(confirmModal())
  await merging; await new Promise(setImmediate)
  assert.equal(sent.length, 1)
  const payload = sent[0].data
  assert.equal(payload.action, 'MERGE')
  assert.equal(payload.sourceTableId, 5)
  assert.equal(payload.targetTableId, 7)
  assert.equal(sent[0].name, 'merge-release')
  assert.equal(payload.expectedSourceSessionId, 500)
  assert.equal(payload.expectedTargetSessionId, 700)
  assert.match(modals[0].content, /原桌立即释放/)
  assert.match(modals[0].content, /重新扫目标桌码/)
  assert.deepEqual(payload.expectedVersions, { 201: 3, 202: 9 })
  assert.equal(payload.reason, '两桌客人是一起的')
  assert.ok(payload.requestId)
  assert.equal(page.submitting.value, false)
})

test('并桌响应丢失使用原端点和原会话重试，成功跳到目标桌，不清理原桌新消费', async () => {
  const requests = []; let broken = true
  const h = harness({ preview: byTable(singleOrderPreview(5), singleOrderPreview(7, 9, 202)),
    mergeRelease: async payload => { requests.push(JSON.parse(JSON.stringify(payload))); if (broken) throw new Error('响应丢失'); return 202 } })
  await h.page.loadPreview(); await h.page.startMerge()
  await h.page.selectMergeTarget({ detail: { value: 1 } }); h.page.reason.value = '客人已搬过去'
  const merging = h.page.confirmMerge(); await new Promise(setImmediate)
  h.modals.at(-1).success(confirmModal()); await merging
  assert.equal(h.page.pendingOperation.value.kind, 'merge-release')
  h.page.preview.value = { ...singleOrderPreview(5), businessSessionId: 501 }
  await h.page.confirmMerge(); assert.equal(requests.length, 1)
  h.storage.set('staffUserId', 2); await h.page.retryOperation(); assert.equal(requests.length, 1)
  h.storage.set('staffUserId', 1); broken = false; await h.page.retryOperation()
  assert.deepEqual(requests[1], requests[0])
  assert.equal(h.page.pendingOperation.value, null)
  assert.match(h.routes.at(-1), /tableId=7/)
})

test('双方会话缺失或员工确认期间切换身份，不提交并桌释放', async () => {
  const missing = { ...singleOrderPreview(5), businessSessionId: null }
  const h = harness({ preview: byTable(missing, singleOrderPreview(7)) })
  await h.page.loadPreview(); await h.page.startMerge(); await h.page.selectMergeTarget({ detail: { value: 1 } })
  h.page.reason.value = '并桌'
  await h.page.confirmMerge(); assert.equal(h.sent.length, 0); assert.equal(h.modals.length, 0)
  const other = harness({ preview: byTable(singleOrderPreview(5), singleOrderPreview(7, 9, 202)) })
  await other.page.loadPreview(); await other.page.startMerge(); await other.page.selectMergeTarget({ detail: { value: 1 } })
  other.page.reason.value = '并桌'
  const merging = other.page.confirmMerge(); await new Promise(setImmediate)
  other.storage.set('staffAccessToken', 'new-employee')
  other.modals.at(-1).success(confirmModal()); await merging
  assert.equal(other.sent.length, 0)
})

test('旧并桌页面重新预览发现源桌已换客，不静默使用新会话提交', async () => {
  let sourceCalls = 0
  const h = harness({ preview: async tableId => Number(tableId) === 5
    ? { ...singleOrderPreview(5), businessSessionId: ++sourceCalls === 1 ? 500 : 501 }
    : singleOrderPreview(7, 9, 202) })
  await h.page.loadPreview(); await h.page.startMerge(); await h.page.selectMergeTarget({ detail: { value: 1 } })
  h.page.reason.value = '并桌'
  await h.page.confirmMerge()
  assert.equal(h.sent.length, 0)
  assert.equal(h.modals.length, 0)
  assert.match(h.toasts.at(-1), /重新开台/)
})

test('分桌必须单笔订单；多笔或无空桌直接提示不进面板', async () => {
  const { page, toasts } = harness()
  await page.loadPreview()
  await page.startSplit()
  assert.equal(page.action.value, '', '多笔订单不能分桌')
  assert.match(toasts.at(-1), /恰好一笔/)
  const single = harness({ preview: byTable(singleOrderPreview(5), singleOrderPreview(7)) })
  await single.page.loadPreview()
  await single.page.startSplit()
  assert.equal(single.page.action.value, 'split')
  assert.equal(single.page.splitItems.value.length, 2)
  const noTarget = harness({ preview: byTable(singleOrderPreview(5), singleOrderPreview(7)), tables: async () => [{ tableId: 5, tableCode: 'A05', status: 2 }] })
  await noTarget.page.loadPreview(); await noTarget.page.startSplit()
  assert.equal(noTarget.page.action.value, '')
  assert.match(noTarget.toasts.at(-1), /暂无可用空桌/)
})

test('分桌步进：整条分出锁定已上桌随迁，部分分出可确认归属，全部移出不可提交', async () => {
  const { page } = harness({ preview: byTable(singleOrderPreview(5), singleOrderPreview(7)) })
  await page.loadPreview()
  await page.startSplit()
  const [oldFashioned, ginTonic] = page.splitItems.value
  page.setMove(oldFashioned, 1)
  assert.deepEqual(JSON.parse(JSON.stringify(page.allocations.value[oldFashioned.id])), { quantity: 1, servedQuantity: 0 })
  page.setServed(oldFashioned, 1)
  assert.equal(page.servedOf(oldFashioned), 1, '部分分出可确认已上桌归属')
  page.setServed(oldFashioned, 5)
  assert.equal(page.servedOf(oldFashioned), 1, '归属不超过分出数量与已上桌数')
  page.setMove(oldFashioned, 2)
  assert.equal(page.moveOf(oldFashioned), 2)
  assert.equal(page.servedOf(oldFashioned), 1, '整条分出锁定全部已上桌随迁')
  page.setMove(ginTonic, 1)
  assert.equal(page.splitReady.value, false, '整单移出必须保留原桌商品')
  page.setMove(ginTonic, 0)
  assert.equal(page.splitReady.value, true)
})

test('分桌提交 SPLIT payload：orderId、逐项数量与已上桌归属、原因与 requestId', async () => {
  const { page, sent, modals } = harness({ preview: byTable(singleOrderPreview(5), singleOrderPreview(7)) })
  await page.loadPreview(); await page.startSplit()
  const [oldFashioned] = page.splitItems.value
  page.setMove(oldFashioned, 2)
  page.selectTarget({ detail: { value: 1 } })
  page.reason.value = '客人分开结账'
  const splitting = page.confirmSplit(); await new Promise(setImmediate)
  assert.equal(modals.length, 1); assert.match(modals[0].content, /单独点单结账/)
  modals.at(-1).success(confirmModal())
  await splitting; await new Promise(setImmediate)
  assert.equal(sent.length, 1)
  const payload = sent[0].data
  assert.equal(payload.action, 'SPLIT')
  assert.equal(payload.orderId, 201)
  assert.equal(payload.sourceTableId, 5)
  assert.equal(payload.targetTableId, 6, '分桌目标是首个空桌 A06')
  assert.deepEqual(payload.expectedVersions, { 201: 3 })
  assert.deepEqual(payload.itemAllocations, [{ itemId: 11, quantity: 2, servedQuantity: 1 }])
  assert.equal(payload.reason, '客人分开结账')
  assert.ok(payload.requestId)
  assert.equal(page.submitting.value, false)
})
