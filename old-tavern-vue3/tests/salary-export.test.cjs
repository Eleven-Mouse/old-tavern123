const test = require('node:test'), assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm'), ts = require('typescript')
const { ref } = require('vue'), compiler = require('vue/compiler-sfc')
const descriptor = compiler.parse(fs.readFileSync(path.join(__dirname, '../src/views/mall/salary/export/index.vue'), 'utf8')).descriptor
const source = ts.transpileModule(descriptor.scriptSetup.content.replace(/^import .*$/gm, '') + '\nglobalThis.s={kind,month,dates,employeeId,busy,error,exportFile,resetDates}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
function harness(permissions = ['*:*:*'], overrides = {}) {
  const calls = [], downloads = []
  const record = kind => async query => { calls.push({ kind, ...query }); return 'xlsx' }
  const context = { ref, onBeforeUnmount() {}, useUserStore: () => ({ getPermissions: permissions }),
    resolveReportShop: async () => ({ shopId: 1 }), download: { excel: (...args) => downloads.push(args) },
    PayrollApi: { exportStatements: record('salary') }, AttributionApi: { exportAttributionReport: record('performance') },
    SocialApi: { exportReport: record('reward') }, ReportApi: { exportSalesReport: record('week') }, ...overrides }
  vm.runInNewContext(source, context)
  return { s: context.s, calls, downloads }
}
test('工资导出读取保存工资单，不调用旧试算接口，并带上所选员工月份', async () => {
  const { s, calls, downloads } = harness(); s.month.value = '2026-10'; s.employeeId.value = 3; await s.exportFile('salary')
  assert.deepEqual(JSON.parse(JSON.stringify(calls)), [{ kind: 'salary', month: '2026-10', employeeId: 3 }])
  assert.match(downloads[0][1], /2026-10\.xlsx$/)
})
test('员工奖励只导出审核通过项，周销量沿用相同日期但不带员工筛选', async () => {
  const { s, calls } = harness(); s.dates.value = ['2026-10-19', '2026-10-25']; s.employeeId.value = 3
  await s.exportFile('performance'); await s.exportFile('reward'); await s.exportFile('week')
  assert.equal(calls[0].employeeId, 3); assert.equal(calls[1].status, 1)
  assert.equal(calls[2].period, 'week'); assert.equal(calls[2].view, 'product'); assert.equal(calls[2].employeeId, undefined)
  assert.ok(calls.every(row => row.startDate === '2026-10-19' && row.endDate === '2026-10-25'))
})
test('查询权限不能代替导出权限；重复点击和失败不触发重复下载', async () => {
  const forbidden = harness(['salary:report:query']); await forbidden.s.exportFile('salary'); assert.equal(forbidden.calls.length, 0)
  let reject, count = 0
  const active = harness(['*:*:*'], { PayrollApi: { exportStatements: () => { count++; return new Promise((_, fail) => { reject = fail }) } } })
  const first = active.s.exportFile('salary'); await active.s.exportFile('salary'); assert.equal(count, 1)
  reject(Error('offline')); await first; assert.ok(active.s.error.value); assert.equal(active.downloads.length, 0); assert.equal(active.s.busy.value, false)
})
