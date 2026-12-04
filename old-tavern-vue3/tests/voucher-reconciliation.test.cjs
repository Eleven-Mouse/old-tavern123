const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')
const compiler = require('vue/compiler-sfc')
const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/voucher/index.vue'), 'utf8')
const descriptor = compiler.parse(source).descriptor
const script = descriptor.scriptSetup.content.replace(/^import .*$/gm, '')
const executable = ts.transpileModule(script + '\n globalThis.subject={form,queryParams,list,total,summary,appliedFilters,filtersChanged,loading,exporting,errorMessage,getList,search,reset,exportData}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const response = (total = 23) => ({ list: [{ id: total }], total, summary: { recordCount: total, pendingCount: total, pendingAmount: total * 20, redeemLogCount: 0, redeemLogAmount: 0, cancelLogCount: 0, cancelLogAmount: 0 } })
const defer = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
function harness(overrides = {}) {
  const calls = { page: [], export: [], download: [], error: [] }
  let unmount
  const api = {
    getVoucherReconciliationPage: async q => { calls.page.push({ ...q }); return response() },
    exportVoucherReconciliation: async q => { calls.export.push({ ...q }); return 'xlsx' },
    ...overrides
  }
  const context = { ref, reactive, computed, VoucherApi: api, useMessage: () => ({ error: text => calls.error.push(text) }), download: { excel: (...args) => calls.download.push(args) }, onMounted() {}, onBeforeUnmount: fn => { unmount = fn } }
  vm.runInNewContext(executable, context)
  return { s: context.subject, calls, unmount: () => unmount() }
}
test('搜索传递全部筛选，重置到第一页；汇总来自全部匹配结果', async () => {
  const { s, calls } = harness()
  Object.assign(s.form, { platform: 'douyin', operatorId: 3, tableCode: ' A01 ', action: 5, dateRange: ['2026-10-01 00:00:00', '2026-10-31 23:59:59'] })
  s.queryParams.pageNo = 4; await s.search()
  assert.equal(calls.page[0].pageNo, 1); assert.equal(calls.page[0].tableCode, 'A01')
  assert.equal(calls.page[0].operatorId, 3); assert.equal(calls.page[0].action, 5)
  assert.equal(calls.page[0].endTime, '2026-10-31 23:59:59'); assert.equal(s.summary.recordCount, 23)
  assert.equal(s.list.value.length, 1); assert.equal(s.total.value, 23)
})
test('导出已查询筛选快照，不带分页参数；文件为xlsx', async () => {
  const { s, calls } = harness(); s.form.platform = 'meituan'; await s.search()
  s.queryParams.pageNo = 3; await s.getList(); await s.exportData()
  assert.equal(calls.export[0].platform, 'meituan'); assert.equal('pageNo' in calls.export[0], false)
  assert.equal('pageSize' in calls.export[0], false); assert.equal(calls.download[0][1], '验券对账.xlsx')
})
test('筛选改动尚未查询时阻止导出，查询后恢复', async () => {
  const { s, calls } = harness(); await s.search(); s.form.tableCode = 'A02'
  assert.equal(s.filtersChanged.value, true); await s.exportData(); assert.equal(calls.export.length, 0)
  await s.search(); assert.equal(s.filtersChanged.value, false); await s.exportData(); assert.equal(calls.export.length, 1)
})
test('重置清空全部字段并返回第一页', async () => {
  const { s, calls } = harness(); Object.assign(s.form, { platform: 'douyin', operatorId: 3, tableCode: 'A01', action: 5, dateRange: ['a', 'b'] })
  s.queryParams.pageNo = 9; await s.reset(); const q = calls.page[0]
  assert.equal(q.pageNo, 1); for (const key of ['platform', 'operatorId', 'tableCode', 'action', 'startTime', 'endTime']) assert.equal(q[key], undefined)
})
test('较旧查询后返回不能覆盖新结果', async () => {
  const first = defer(), second = defer(); let n = 0
  const { s } = harness({ getVoucherReconciliationPage: () => (++n === 1 ? first.promise : second.promise) })
  const a = s.search(), b = s.search(); second.resolve(response(2)); await b
  first.resolve(response(99)); await a; assert.equal(s.total.value, 2); assert.equal(s.loading.value, false)
})
test('最新查询失败清空旧结果和导出条件，重试后恢复', async () => {
  let failed = false; const { s, calls } = harness({ getVoucherReconciliationPage: async () => { if (failed) throw Error('network'); return response() } })
  await s.search(); failed = true; await s.search(); await s.exportData()
  assert.equal(s.list.value.length, 0); assert.equal(s.total.value, 0); assert.equal(s.appliedFilters.value, undefined)
  assert.ok(s.errorMessage.value); assert.equal(calls.export.length, 0)
  failed = false; await s.search(); assert.equal(s.errorMessage.value, ''); assert.equal(s.total.value, 23)
})
test('导出期间阻止重复请求，失败后可重试', async () => {
  const pending = defer(); let n = 0
  const { s, calls } = harness({ exportVoucherReconciliation: () => { n++; return pending.promise } })
  await s.search(); const job = s.exportData(); await s.exportData(); assert.equal(n, 1)
  pending.reject(Error('network')); await job; assert.equal(s.exporting.value, false); assert.equal(calls.error.length, 1)
})
test('卸载后忽略返回数据和下载', async () => {
  const pending = defer(); const { s, unmount } = harness({ getVoucherReconciliationPage: () => pending.promise })
  const job = s.search(); unmount(); pending.resolve(response()); await job; assert.equal(s.total.value, 0)
  const exported = defer(); const h = harness({ exportVoucherReconciliation: () => exported.promise }); await h.s.search()
  const download = h.s.exportData(); h.unmount(); exported.resolve('xlsx'); await download; assert.equal(h.calls.download.length, 0)
})
test('真实SFC编译通过，并声明脱敏、凭证口径及操作权限', () => {
  const compiled = compiler.compileScript(descriptor, { id: 'voucher-reconciliation', inlineTemplate: true })
  assert.ok(compiled.content); assert.match(source, /voucherCodeMasked/); assert.doesNotMatch(source, /row\.voucherCode\b/)
  for (const permission of ['voucher:export', 'voucher:import']) assert.ok(source.includes(permission))
  assert.match(source, /未留存独立的平台核销回执/); assert.match(source, /:formatter="dateFormatter"/)
})

test('缺少平台撤销凭证时不展示本地取消入口', () => { assert.ok(!source.includes('@click="cancel(row)"')); assert.ok(source.includes('需平台核对')) })
