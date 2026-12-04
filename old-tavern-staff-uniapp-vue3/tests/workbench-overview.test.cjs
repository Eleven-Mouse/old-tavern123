const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const source = fs.readFileSync(path.join(__dirname, '../pages/workbench/index.vue'), 'utf8')
  .match(/<script setup>([\s\S]*?)<\/script>/)[1].replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')

function harness() {
  let snapshot = [], tableFailure = false, permissionFailure = false, callFailure = false, syncOptions
  const scrolls = []
  const context = vm.createContext({ ref, computed, ...require('./table-work-helper.cjs'),
    onLoad() {}, onShow() {}, onHide() {}, onUnload() {}, onPullDownRefresh() {},
    staffSecureWebSocketUrl: () => '',
    createStaffSync: options => { syncOptions = options; return { start() {}, stop() {}, refresh() {} } },
    staffTableList: async () => { if (tableFailure) throw Error('tables offline'); return snapshot },
    staffOrderPermissions: async () => { if (permissionFailure) throw Error('permissions offline'); return { create: true, operate: true } },
    staffPaymentAssistance: async () => { if (callFailure) throw Error('calls offline'); return [{ id: 7 }] },
    uni: { getStorageSync: () => 'staff-a', setStorageSync() {}, pageScrollTo: value => scrolls.push(value) }
  })
  vm.runInContext(source + '\nglobalThis.page={tables,hasTableSnapshot,workbenchCards,tableFilters,visibleTables,tableKeyword,activeArea,tableFilter,selectWorkTables,loadTables,permissions,paymentTasks,permissionError,paymentError}', context)
  return { page: context.page, scrolls, sync: () => syncOptions,
    snapshot: value => { snapshot = value },
    fail: (tables, permissions, calls) => { tableFailure = tables; permissionFailure = permissions; callFailure = calls },
    load: () => context.page.loadTables({ isCurrent: () => true }) }
}
const counts = page => Array.from(page.workbenchCards.value, item => item.value)

test('桌台概览和筛选共用状态口径，并桌源桌、已开台和未知状态不计工作量', async () => {
  const h = harness()
  assert.equal(h.page.hasTableSnapshot.value, false)
  h.snapshot([0, 1, 2, 3, 4, 5, 6, 99].map(status => ({ tableId: status, tableCode: `A${status}`, status }))
    .concat([{ tableId: 10, status: 3, mergedIntoTableCode: 'A2' }, { tableId: 11, status: 5, mergedIntoTableId: 2 }]))
  await h.load()
  assert.deepEqual(counts(h.page), [3, 1, 1])
  for (const card of h.page.workbenchCards.value) {
    h.page.tableFilter.value = card.key
    assert.equal(h.page.visibleTables.value.length, card.value)
  }
  h.page.tableFilter.value = 'ALL'
  assert.equal(h.page.visibleTables.value.length, 10)
})

test('点击卡片清除搜索和区域限制、定位桌台；快照变化后保留筛选并更新数量', async () => {
  const h = harness()
  h.snapshot([{ tableId: 1, tableCode: 'A01', areaName: '大厅', status: 4 }]); await h.load()
  h.page.tableKeyword.value = 'B'; h.page.activeArea.value = '露台'
  h.page.selectWorkTables('SERVICE')
  assert.equal(h.page.tableKeyword.value, ''); assert.equal(h.page.activeArea.value, '')
  assert.equal(h.page.visibleTables.value.length, 1)
  assert.equal(h.scrolls[0].selector, '#table-overview')
  for (const [status, expected] of [[5, [0, 1, 0]], [6, [0, 0, 1]], [0, [0, 0, 0]]]) {
    h.snapshot([{ tableId: 1, tableCode: 'A01', status }]); await h.load()
    assert.deepEqual(counts(h.page), expected)
    assert.equal(h.page.tableFilter.value, 'SERVICE')
    assert.equal(h.page.visibleTables.value.length, 0)
  }
})

test('权限和呼叫失败不阻断桌台；权限失败关闭操作，桌台失败保留旧快照', async () => {
  const h = harness()
  h.snapshot([{ tableId: 1, status: 3 }]); await h.load()
  h.fail(false, true, true)
  h.snapshot([{ tableId: 1, status: 6 }]); await h.load()
  assert.deepEqual(counts(h.page), [0, 0, 1])
  assert.equal(h.page.permissions.value.operate, false)
  assert.ok(h.page.permissionError.value); assert.ok(h.page.paymentError.value)
  assert.equal(h.page.paymentTasks.value[0].id, 7)
  h.fail(true, false, false)
  await assert.rejects(h.load(), /tables offline/)
  assert.deepEqual(counts(h.page), [0, 0, 1])
  assert.equal(h.page.permissionError.value, ''); assert.equal(h.page.paymentError.value, '')
})

test('无效请求不能回填，身份变化清除桌台、统计及错误', async () => {
  const h = harness()
  h.snapshot([{ tableId: 1, status: 5 }])
  await h.page.loadTables({ isCurrent: () => false })
  assert.equal(h.page.hasTableSnapshot.value, false)
  await h.load(); assert.deepEqual(counts(h.page), [0, 1, 0])
  h.sync().onIdentityChange()
  assert.equal(h.page.hasTableSnapshot.value, false)
  assert.deepEqual(counts(h.page), [0, 0, 0])
  assert.equal(h.page.paymentTasks.value.length, 0)
  assert.equal(h.page.permissions.value.operate, false)
})
