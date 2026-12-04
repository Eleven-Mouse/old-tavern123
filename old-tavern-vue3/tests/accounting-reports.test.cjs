const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')
const compiler = require('vue/compiler-sfc')
const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/order/analysis/ReportWorkspace.vue'), 'utf8')
const descriptor = compiler.parse(source).descriptor
const script = descriptor.scriptSetup.content.replace(/^import .*$/gm, '')
const executable = ts.transpileModule(script + '\nglobalThis.subject={form,active,sales,payroll,applied,changed,canExport,groups,tabs,loading,exporting,errorMessage,load,reset,exportCurrent,money}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const roster = { exports: {} }
vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.join(__dirname, '../src/views/mall/salary/employeeRoster.ts'), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText, roster)
const summary = { orderCount: 1, quantity: 2, cupCount: 1, unknownUnitQuantity: 0, missingCostLines: 1, unallocatedLines: 0, salesAmount: 80, knownSalesAmount: 80, costAmount: null, grossProfit: null }
const salesResult = (value = 80) => ({ startDate: '2026-10-21', endDate: '2026-10-21', dayStart: '06:00', lines: [], summary: { ...summary, salesAmount: value }, products: [{ id: 101, name: '测试酒', summary }], tables: [], servers: [], previousProducts: [] })
const payrollResult = () => ({ enabled: true, shopId: 1, startDate: '2026-10-01', endDate: '2026-10-21', daily: [], monthly: [], unknownUnitQuantity: 2, legacyQuantity: 3 })
const defer = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
function harness(overrides = {}, mode = 'all', permissions = ['*:*:*'], directory = async () => []) {
  const calls = { sales: [], payroll: [], exports: [], downloads: [], errors: [] }; let mount, unmount
  const context = { ...roster.exports, getSimpleUserList: directory, resolveReportShop: async () => ({ shopId: 1 }), ref, reactive, computed, defineProps: () => ({ mode }), withDefaults: (p, d) => ({ ...d, ...p }), useUserStore: () => ({ getPermissions: permissions }), useMessage: () => ({ error: value => calls.errors.push(value) }), onMounted: fn => { mount = fn }, onBeforeUnmount: fn => { unmount = fn }, download: { excel: (...args) => calls.downloads.push(args) }, Api: {
    getSalesReport: async q => { calls.sales.push(q); return salesResult() },
    getPayrollReport: async q => { calls.payroll.push(q); return payrollResult() },
    exportSalesReport: async q => { calls.exports.push({ kind: 'sales', ...q }); return 'xlsx' },
    exportPayrollReport: async q => { calls.exports.push({ kind: 'salary', ...q }); return 'xlsx' }, ...overrides
  } }
  context.WorkApi = { getPayrollReport: context.Api.getPayrollReport, exportPayrollReport: context.Api.exportPayrollReport }; vm.runInNewContext(executable, context); context.subject.form.shopId = 1
  return { s: context.subject, calls, context, mount: () => mount(), unmount: () => unmount() }
}
test('销售查询传递门店、完整营业日和商品筛选，未知毛利不显示成零', async () => {
  const { s, calls } = harness(); Object.assign(s.form, { shopId: 1, dates: ['2026-10-01', '2026-10-21'], categoryId: ' 10 ', productId: 101, tableId: 5, serverId: 3 }); await s.load()
  assert.equal(calls.sales[0].startDate, '2026-10-01'); assert.equal(calls.sales[0].endDate, '2026-10-21'); assert.equal(calls.sales[0].categoryId, '10'); assert.equal(calls.sales[0].shopId, 1)
  assert.equal(s.money(s.sales.value.summary.grossProfit), '未知'); assert.equal(s.money(0), '¥ 0.00')
})
test('主调入口仅查询门店和营业日，不把商品/服务员筛选带入薪酬', async () => {
  const { s, calls } = harness({}, 'daily'); Object.assign(s.form, { shopId: 1, productId: 101, serverId: 3, categoryId: '10' }); await s.load()
  assert.equal(calls.sales.length, 0); assert.equal(calls.payroll.length, 1); assert.equal(calls.payroll[0].period, 'month')
  for (const key of ['productId', 'categoryId', 'serverId', 'tableId']) assert.equal(key in calls.payroll[0], false)
})
test('切换标签后的旧查询不会覆盖新报表', async () => {
  const old = defer(), newer = defer(); let n = 0
  const { s } = harness({ getSalesReport: () => (++n === 1 ? old.promise : newer.promise) }); const a = s.load(); s.active.value = 'table'; const b = s.load()
  newer.resolve(salesResult(48)); await b; old.resolve(salesResult(999)); await a
  assert.equal(s.sales.value.summary.salesAmount, 48); assert.equal(s.applied.value.view, 'table')
})
test('查询失败清空旧结果并禁止导出，重试可恢复', async () => {
  let fail = false; const { s, calls } = harness({ getSalesReport: async () => { if (fail) throw Error('network'); return salesResult() } })
  await s.load(); fail = true; await s.load(); await s.exportCurrent(); assert.equal(s.sales.value, undefined); assert.equal(s.applied.value, undefined); assert.ok(s.errorMessage.value); assert.equal(calls.exports.length, 0)
  fail = false; await s.load(); assert.equal(s.errorMessage.value, ''); assert.equal(s.sales.value.summary.salesAmount, 80)
})
test('条件变更先查询再导出，导出使用查询快照且不带分页', async () => {
  const { s, calls } = harness(); await s.load(); s.form.productId = 101; await s.exportCurrent(); assert.equal(calls.exports.length, 0)
  await s.load(); await s.exportCurrent(); assert.equal(calls.exports[0].productId, 101); assert.equal('pageNo' in calls.exports[0], false); assert.match(calls.downloads[0][1], /\.xlsx$/)
})
test('各标签导出匹配报表类型，薪酬日表和月表分开', async () => {
  const { s, calls } = harness()
  for (const [tab, view] of [['week', 'product'], ['month', 'detail'], ['product', 'product'], ['table', 'table'], ['server', 'server'], ['detail', 'detail'], ['salary', 'monthly'], ['daily', 'daily']]) {
    s.active.value = tab; await s.load(); await s.exportCurrent(); assert.equal(calls.exports.at(-1).view, view)
  }
})
test('查询权限不授予导出权限，销售权限不显示薪酬标签', async () => {
  const { s, calls } = harness({}, 'all', ['order:analysis:query']); await s.load(); await s.exportCurrent()
  assert.equal(s.canExport.value, false); assert.equal(calls.exports.length, 0); assert.equal(s.tabs.value.some(t => t.name === 'salary'), false)
})

test('员工服务页无订单也显示启用名录，按员工筛选不会混入其他空业绩员工', async () => {
  const f = harness({}, 'server', ['*:*:*'], async () => [{ id: 3, nickname: '王宁' }, { id: 4, nickname: '李悦' }]); await f.s.load()
  assert.equal(f.s.groups.value.length, 2); assert.equal(f.s.groups.value[0].name, '王宁'); assert.equal(f.s.groups.value[0].summary.salesAmount, 0)
  f.s.form.serverId = 4; await f.s.load(); assert.equal(f.s.groups.value.length, 1); assert.equal(f.s.groups.value[0].id, 4)
})
test('只有薪酬查询权限时默认进入薪酬，没有查询权限不发请求', async () => {
  const one = harness({}, 'all', ['salary:report:query']); one.mount(); await Promise.resolve(); assert.equal(one.calls.sales.length, 0); assert.equal(one.calls.payroll.length, 1)
  const none = harness({}, 'all', []); none.mount(); assert.equal(none.calls.sales.length, 0); assert.ok(none.s.errorMessage.value)
})
test('导出防重复提交，失败后清理状态并可重试', async () => {
  const pending = defer(); let n = 0; const { s, calls } = harness({ exportSalesReport: () => { n++; return pending.promise } }); await s.load()
  const a = s.exportCurrent(); await s.exportCurrent(); assert.equal(n, 1); pending.reject(Error('network')); await a; assert.equal(s.exporting.value, false); assert.equal(calls.errors.length, 1)
})
test('卸载后忽略返回数据与下载', async () => {
  const pending = defer(); const h = harness({ getSalesReport: () => pending.promise }); const job = h.s.load(); h.unmount(); pending.resolve(salesResult()); await job; assert.equal(h.s.sales.value, undefined)
  const exported = defer(); const h2 = harness({ exportSalesReport: () => exported.promise }); await h2.s.load(); const download = h2.s.exportCurrent(); h2.unmount(); exported.resolve('xlsx'); await download; assert.equal(h2.calls.downloads.length, 0)
})
test('重置保留门店，清空日期和商品等筛选', async () => {
  const { s, calls } = harness(); Object.assign(s.form, { shopId: 2, dates: ['2026-10-01', '2026-10-21'], categoryId: '10', productId: 101 }); await s.reset()
  assert.equal(calls.sales[0].shopId, 2); assert.equal(calls.sales[0].startDate, undefined); assert.equal(calls.sales[0].productId, undefined)
})
test('共享组件及四个既有入口SFC编译通过', () => {
  assert.ok(compiler.compileScript(descriptor, { id: 'accounting-workspace', inlineTemplate: true }).content)
  for (const file of ['order/analysis/index.vue', 'salary/bartender-cups/index.vue', 'salary/server-commission/index.vue', 'salary/export/index.vue']) {
    const input = fs.readFileSync(path.join(__dirname, '../src/views/mall', file), 'utf8'); const component = compiler.parse(input).descriptor
    assert.ok(compiler.compileScript(component, { id: file, inlineTemplate: true }).content); assert.match(input, file.includes('bartender-cups') ? /PayrollStatements/ : file.includes('server-commission') ? /CustomerPerformance/ : file.includes('salary/export') ? /exportFile/ : /SalesAnalysis/)
  }
})


test('薪酬入口自动补齐本店，导出沿用本店且重置不丢失关联', async () => {
  const f = harness({}, 'daily'); f.s.form.shopId = undefined
  await f.s.load(); assert.equal(f.calls.payroll[0].shopId, 1)
  await f.s.exportCurrent(); assert.equal(f.calls.exports[0].shopId, 1)
  f.s.form.dates = ['2026-10-01', '2026-10-21']; await f.s.reset()
  assert.equal(f.s.form.shopId, 1); assert.equal(f.s.form.dates, undefined)
})

test('本店配置异常不查询或导出，重新查询可恢复', async () => {
  const f = harness({}, 'daily'); f.s.form.shopId = undefined
  f.context.resolveReportShop = async () => ({ error: '请核对单店配置' })
  await f.s.load(); await f.s.exportCurrent()
  assert.equal(f.calls.payroll.length, 0); assert.equal(f.calls.exports.length, 0)
  assert.match(f.s.errorMessage.value, /单店配置/); assert.equal(f.s.loading.value, false)
  f.context.resolveReportShop = async () => ({ shopId: 9 })
  await f.s.load(); assert.equal(f.calls.payroll[0].shopId, 9)
})

test('初始化店铺时切换标签或卸载，不发送迟到的查询', async () => {
  for (const action of ['switch', 'unmount']) {
    const f = harness({}, 'daily'), pending = defer(); f.s.form.shopId = undefined
    f.context.resolveReportShop = () => pending.promise
    const first = f.s.load()
    if (action === 'switch') {
      f.s.active.value = 'salary'; f.context.resolveReportShop = async () => ({ shopId: 9 })
      await f.s.load()
    } else f.unmount()
    pending.resolve({ shopId: 8 }); await first
    assert.equal(f.calls.payroll.length, action === 'switch' ? 1 : 0)
    assert.notEqual(f.s.form.shopId, 8)
  }
})
