const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')
const compiler = require('vue/compiler-sfc')
const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/order/analysis/SalesAnalysis.vue'), 'utf8')
const descriptor = compiler.parse(source).descriptor
const executable = ts.transpileModule(descriptor.scriptSetup.content.replace(/^import .*$/gm, '') + '\nglobalThis.subject={form,view,sort,pageNo,pageSize,shopId,result,applied,loading,error,changed,canExport,load,search,reset,exportCurrent,changeRate,money,changePreset,switchView}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const summary = { orderCount: 1, quantity: 2, cupCount: 1, unknownUnitQuantity: 0, missingCostLines: 1, unallocatedLines: 0, salesAmount: 50, knownSalesAmount: 50, costAmount: null, grossProfit: null }
const data = () => ({ startDate: '2026-10-19', endDate: '2026-10-25', dayStart: '06:00', previousStartDate: '2026-10-12', previousEndDate: '2026-10-18', previousQuantity: 0, summary, options: { products: [], categories: [], tables: [], servers: [] }, rows: [], trend: [], months: [], categories: [], hours: [], units: {}, ranking: [], total: 0 })
const defer = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { promise, resolve } }
function harness(overrides = {}, permissions = ['*:*:*']) {
  const calls = { queries: [], exports: [], downloads: [] }; let unmount, mount, activate, deactivate
  const context = { ref, reactive, computed, useUserStore: () => ({ getPermissions: permissions }), resolveReportShop: async () => ({ shopId: 42 }), onMounted: fn => { mount = fn }, onActivated: fn => { activate = fn }, onDeactivated: fn => { deactivate = fn }, onBeforeUnmount: fn => { unmount = fn }, useMessage: () => ({ error: () => {} }), download: { excel: (...args) => calls.downloads.push(args) }, Api: {
    getAnalysis: async q => { calls.queries.push(q); return data() }, exportAnalysis: async q => { calls.exports.push(q); return 'xlsx' }, ...overrides
  } }
  vm.runInNewContext(executable, context)
  return { s: context.subject, context, calls, mount: () => mount(), activate: () => activate(), deactivate: () => deactivate(), unmount: () => unmount() }
}

test('首次进入只查询一次，返回缓存页面重新解析快捷营业日并回到首页', async () => {
  const h = harness({}, ['order:analysis:query'])
  h.mount(); await new Promise(resolve => setImmediate(resolve)); await h.activate()
  assert.equal(h.calls.queries.length, 1)
  h.s.form.preset = 'today'; h.s.pageNo.value = 3
  h.deactivate(); await h.activate()
  assert.equal(h.calls.queries.length, 2)
  assert.equal(h.calls.queries[1].preset, 'today')
  assert.equal(h.calls.queries[1].startDate, undefined)
  assert.equal(h.calls.queries[1].pageNo, 1)
})

test('选择今日立即查询，自定义日期未选完整时不请求', async () => {
  const { s, calls } = harness()
  s.form.preset = 'today'; s.pageNo.value = 3; await s.changePreset()
  assert.equal(calls.queries.length, 1)
  assert.equal(calls.queries[0].preset, 'today')
  assert.equal(calls.queries[0].pageNo, 1)
  s.form.preset = 'custom'; await s.changePreset()
  assert.equal(calls.queries.length, 1)
  assert.equal(s.form.dates, undefined)
})

for (const [view, preset] of [['month', 'thisMonth'], ['week', 'thisWeek']]) {
  test(`今日切换到${view}时查询对应周期并同步营业日选择`, async () => {
    const { s, calls } = harness()
    s.form.preset = 'today'; s.form.productId = '105'; s.pageNo.value = 3
    s.view.value = view; await s.switchView()
    assert.equal(s.form.preset, preset)
    assert.equal(calls.queries.length, 1)
    assert.equal(calls.queries[0].preset, preset)
    assert.equal(calls.queries[0].view, view)
    assert.equal(calls.queries[0].pageNo, 1)
    assert.equal(calls.queries[0].productId, 105)
  })
}

test('月汇总切回周对比不沿用本月，自定义日期不残留在请求中', async () => {
  const { s, calls } = harness()
  s.form.preset = 'custom'; s.form.dates = ['2026-10-01', '2026-10-01']
  s.view.value = 'month'; await s.switchView()
  assert.equal(s.form.dates, undefined)
  assert.equal(calls.queries[0].startDate, undefined)
  assert.equal(calls.queries[0].endDate, undefined)
  s.view.value = 'week'; await s.switchView()
  assert.equal(calls.queries[1].preset, 'thisWeek')
  assert.equal(calls.queries[1].period, 'week')
})

test('商品桌台服务员和经营明细切换保留所选日期与筛选', async () => {
  const { s, calls } = harness()
  s.form.preset = 'custom'; s.form.dates = ['2026-10-20', '2026-10-27']; s.form.tableId = '5'
  for (const view of ['product', 'table', 'server', 'detail']) {
    s.view.value = view; await s.switchView()
    const selected = calls.queries.at(-1)
    assert.equal(selected.preset, 'custom')
    assert.equal(selected.startDate, '2026-10-20')
    assert.equal(selected.endDate, '2026-10-27')
    assert.equal(selected.tableId, 5)
  }
})

test('离开页面后的迟到响应不覆盖重新进入时的新数据', async () => {
  const pending = defer(); let count = 0
  const h = harness({ getAnalysis: async () => ++count === 1 ? pending.promise : { ...data(), total: 8 } })
  h.s.shopId.value = 42
  const old = h.s.load(); h.deactivate(); await h.activate()
  pending.resolve({ ...data(), total: 999 }); await old
  assert.equal(h.s.result.value.total, 8)
})

test('经营页自动解析唯一真实本店，分页与导出保留本店且不依赖手填ID', async () => {
  const { s, calls } = harness(); await s.load()
  assert.equal(calls.queries[0].shopId, 42); assert.equal(calls.queries[0].pageSize, 20)
  await s.exportCurrent(); assert.equal(calls.exports[0].shopId, 42)
  assert.equal(calls.exports[0].preset, 'custom'); assert.equal(calls.exports[0].startDate, '2026-10-19')
  assert.equal('pageNo' in calls.exports[0], false); assert.equal('pageSize' in calls.exports[0], false)
  assert.doesNotMatch(descriptor.template.content, /门店ID|form\.shopId/)
})

test('本店配置歧义时不查询、不导出，重试可恢复', async () => {
  const h = harness(); h.context.resolveReportShop = async () => ({ error: '无法唯一确定本店' })
  await h.s.load(); await h.s.exportCurrent(); assert.equal(h.calls.queries.length, 0); assert.equal(h.calls.exports.length, 0); assert.match(h.s.error.value, /唯一/)
  h.context.resolveReportShop = async () => ({ shopId: 71 }); await h.s.load(); assert.equal(h.calls.queries[0].shopId, 71)
})

test('筛选改变后禁止导出，查询后固定实际日期且导出不带分页', async () => {
  const { s, calls } = harness(); await s.load(); s.form.productId = '105'; await s.exportCurrent(); assert.equal(calls.exports.length, 0)
  await s.search(); await s.exportCurrent(); assert.equal(calls.exports[0].productId, 105); assert.equal(calls.exports[0].endDate, '2026-10-25')
  assert.equal(s.money(null), '未知'); assert.equal(s.changeRate.value, '无可比基数')
})

test('快速切换视图时迟到响应与卸载后响应均被忽略', async () => {
  const pending = defer(); let count = 0
  const h = harness({ getAnalysis: async () => ++count === 1 ? pending.promise : { ...data(), total: 8 } })
  h.s.shopId.value = 42; const old = h.s.load(); h.s.view.value = 'month'; await h.s.load()
  pending.resolve({ ...data(), total: 999 }); await old; assert.equal(h.s.result.value.total, 8)
  const late = defer(); const h2 = harness({ getAnalysis: () => late.promise }); h2.s.shopId.value = 42
  const job = h2.s.load(); h2.unmount(); late.resolve(data()); await job; assert.equal(h2.s.result.value, undefined)
})

test('日期缺失或范围超过366天在发送请求前拦截，重置保留本店', async () => {
  const { s, calls } = harness(); s.form.preset = 'custom'; await s.load(); assert.equal(calls.queries.length, 0)
  s.form.dates = ['2026-01-01', '2027-01-02']; await s.load(); assert.equal(calls.queries.length, 0)
  s.shopId.value = 71; s.form.productId = '105'; s.pageNo.value = 9; await s.reset(); assert.equal(calls.queries[0].shopId, 71); assert.equal(calls.queries[0].pageNo, 1); assert.equal(calls.queries[0].productId, undefined)
})

test('查询权限和导出权限分离，无权限时不调用接口', async () => {
  const h = harness({}, ['order:analysis:query']); await h.s.load(); await h.s.exportCurrent(); assert.equal(h.calls.exports.length, 0)
  const none = harness({}, []); await none.s.load(); assert.equal(none.calls.queries.length, 0); assert.match(none.s.error.value, /权限/)
})

test('真实经营页面SFC可编译，月汇总与明细分别展示并使用服务端分页', () => {
  assert.ok(compiler.compileScript(descriptor, { id: 'sales-analysis', inlineTemplate: true }).content)
  assert.match(source, /月度汇总/); assert.match(source, /el-pagination/); assert.match(source, /view === 'detail'/)
})
