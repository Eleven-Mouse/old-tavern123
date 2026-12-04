const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')
const compiler = require('vue/compiler-sfc')
const file = '../src/views/mall/salary/PayrollStatements.vue'
const source = fs.readFileSync(path.join(__dirname, file), 'utf8')
const descriptor = compiler.parse(source).descriptor
const helpers = { exports: {} }
const roster = { exports: {} }
vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.join(__dirname, '../src/views/mall/salary/employeeRoster.ts'), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText, roster)
vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.join(__dirname, '../src/views/mall/salary/payrollPresentation.ts'), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText, helpers)
const executable = ts.transpileModule(descriptor.scriptSetup.content.replace(/^import .*$/gm, '') + '\nglobalThis.subject={open,load,rows,selected,pay,payment,pendingPayment,reason,employeeId,busy,error,transition,resolvePendingPayment,keyword,filter,paymentFilter,filteredRows,summary,openPayment,paymentVisible,closeDetail,employees,rosterWarning,openRow,generateVisible}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const tick = () => new Promise(resolve => setImmediate(resolve))
const statement = { id: 1, employeeId: 3, employeeName: '测试员工', month: '2026-09', revision: 1, status: 'FROZEN', version: 2, snapshot: '{}', baseAmount: 200, tierAmount: 200, rewardAmount: 0, totalAmount: 400 }
function harness(overrides = {}, storage = new Map(), directory = async () => [], sources = {}) {
  let mounted; const calls = [], warnings = []
  const api = { workspace: async () => [{ ...statement, paidAmount: 0, openIssues: 0, checked: false }], detail: async id => ({ statement: { ...statement, id }, entries: [], paidAmount: 0, periodOutstanding: 400, openIssues: 0 }), pay: async (id, req) => calls.push({ id, ...req }), action: async () => {}, ...overrides }
  const c = { WorkApi: { getPayrollReport: async () => ({ enabled: true, monthly: [] }) }, ref, reactive, computed, ...helpers.exports, ...roster.exports, Api: api, defineProps: () => ({}), withDefaults: () => ({ paymentsOnly: false }), useUserStore: () => ({ getUser: { id: 8 }, getPermissions: ['*:*:*'] }), useMessage: () => ({ warning: s => warnings.push(s) }), getSimpleUserList: directory, onMounted: fn => { mounted = fn }, onBeforeUnmount: () => {}, crypto: { randomUUID: () => `request-${calls.length + 1}` }, localStorage: { getItem: k => storage.get(k), setItem: (k, v) => storage.set(k, v), removeItem: k => storage.delete(k) } }
  c.ProductionApi = { getProductionStatistics: sources.production || (async () => ({ rows: [], events: [] })) }
  if (sources.payroll) c.WorkApi.getPayrollReport = sources.payroll
  if (sources.permissions) c.useUserStore = () => ({ getUser: { id: 8 }, getPermissions: sources.permissions })
  vm.runInNewContext(executable + '\nglobalThis.productionSubject={actualProduction: typeof actualProduction === "undefined" ? undefined : actualProduction, warning: typeof productionWarning === "undefined" ? undefined : productionWarning}', c); mounted()
  return { s: c.subject, production: c.productionSubject, calls, warnings, storage }
}

test('未启用工资且未生成工资单，仍按制作员工汇总本月实际出杯', async () => {
  const h = harness({ workspace: async () => [] }, new Map(), async () => [{ id: 3, nickname: '员工甲' }], {
    payroll: async () => ({ enabled: false, monthly: [] }),
    production: async () => ({ rows: [
      { makerId: 3, statDate: '2026-10-26', cupCount: 2, pendingQuantity: 0 },
      { makerId: 3, statDate: '2026-10-27', cupCount: 3, pendingQuantity: 1 },
      { makerId: 4, statDate: '2026-10-27', cupCount: 10, pendingQuantity: 0 }
    ] })
  }); await tick()
  assert.equal(h.s.filteredRows.value.length, 1)
  assert.equal(h.production.actualProduction(3).cupCount, 5)
  assert.equal(h.production.actualProduction(3).pendingQuantity, 1)
  assert.equal(h.production.actualProduction(5).cupCount, 0)
  assert.equal(h.s.filteredRows.value[0].totalAmount, null)
})

test('出品查询失败清除上次杯数，明确提示而不是显示零杯', async () => {
  let failed = false
  const h = harness({}, new Map(), async () => [], { production: async () => {
    if (failed) throw Error('offline')
    return { rows: [{ makerId: 3, cupCount: 2, pendingQuantity: 0 }] }
  } }); await tick()
  assert.equal(h.production.actualProduction(3).cupCount, 2)
  failed = true; await h.s.load()
  assert.equal(h.production.actualProduction(3), undefined)
  assert.match(h.production.warning.value, /读取失败/)
  assert.equal(h.s.rows.value.length, 1)
})

test('没有出品查询权限时不请求接口，也不把工资试算杯数冒充实际出杯', async () => {
  let called = false
  const h = harness({}, new Map(), async () => [], {
    permissions: ['salary:report:query'],
    payroll: async () => ({ enabled: true, monthly: [{ makerId: 3, cupCount: 8 }] }),
    production: async () => { called = true; return { rows: [] } }
  }); await tick()
  assert.equal(called, false)
  assert.equal(h.production.actualProduction(3), undefined)
  assert.match(h.production.warning.value, /权限/)
})

test('工时工资查询失败不遮住已有实际出杯', async () => {
  const h = harness({}, new Map(), async () => [], {
    payroll: async () => { throw Error('payroll failed') },
    production: async () => ({ rows: [{ makerId: 3, cupCount: 2, pendingQuantity: 0 }] })
  }); await tick()
  assert.equal(h.production.actualProduction(3).cupCount, 2)
  assert.equal(h.s.rows.value.length, 1)
})
test('发放响应丢失后持久化原编号，刷新页面仍以相同金额与凭证重试', async () => {
  const storage = new Map(); let original
  const first = harness({ pay: async (id, req) => { original = { id, ...req }; throw Error('response lost') } }, storage)
  await tick(); await first.s.open(1); Object.assign(first.s.payment, { amount: 100, paidDate: '2026-10-26', reference: '银行流水123' }); first.s.reason.value = '实际支付确认'
  await first.s.pay(); assert.equal(storage.size, 1); assert.ok(first.s.error.value)
  const second = harness({}, storage); await tick(); await second.s.open(1)
  assert.equal(second.s.payment.amount, 100); second.s.payment.amount = 200; await second.s.pay()
  assert.deepEqual(JSON.parse(JSON.stringify(second.calls[0])), JSON.parse(JSON.stringify(original))); assert.equal(storage.size, 0)
})
test('未知发放结果未核对时不能切到其他工资单登记', async () => {
  const h = harness({ pay: async () => { throw Error('timeout') } }); await tick(); await h.s.open(1)
  Object.assign(h.s.payment, { amount: 100, paidDate: '2026-10-26', reference: '转账凭证' }); h.s.reason.value = '人工确认'
  await h.s.pay(); await h.s.open(2); assert.equal(h.s.selected.value.statement.id, 1); assert.match(h.s.error.value, /上次/)
})
test('发放缺少实际凭证或说明时不发请求', async () => {
  const h = harness(); await tick(); await h.s.open(1); h.s.payment.amount = 100; await h.s.pay(); assert.equal(h.calls.length, 0); assert.equal(h.warnings.length, 1)
})
test('查询失败清理上次工资列表，不将旧结果冒充新条件', async () => {
  let fail = false; const h = harness({ workspace: async () => { if (fail) throw Error('failed'); return [{ ...statement, paidAmount: 0, openIssues: 0, checked: false }] } }); await tick(); assert.equal(h.s.rows.value.length, 1)
  fail = true; await h.s.load(); assert.equal(h.s.rows.value.length, 0); assert.ok(h.s.error.value)
})
test('未知请求必须经服务端查验终止后才能释放本地待定记录', async () => {
  let resolved
  const h = harness({ pay: async () => { throw Error('timeout') }, resolvePaymentRequest: async (id, data) => { resolved = { id, data }; return 'CANCEL_PAY' } }); await tick(); await h.s.open(1)
  Object.assign(h.s.payment, { amount: 100, paidDate: '2026-10-26', reference: '银行凭证' }); h.s.reason.value = '实际发放'; await h.s.pay()
  const original = h.s.pendingPayment.value.data.requestId; await h.s.resolvePendingPayment(); assert.equal(resolved.data.requestId, original)
  assert.equal(h.s.pendingPayment.value, undefined); assert.equal(h.storage.size, 0)
})
test('新增页面与员工选择组件通过实际Vue模板编译', () => {
  for (const file of ['PayrollStatements.vue', 'EmployeeSelect.vue', 'attendance/index.vue', 'activities/index.vue', 'payments/index.vue', 'production-cups/index.vue']) {
    const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/salary', file), 'utf8')
    const parsed = compiler.parse(source); assert.deepEqual(parsed.errors, []); assert.ok(compiler.compileScript(parsed.descriptor, { id: file, inlineTemplate: true }).content)
  }
})

test('汇总只统计冻结金额，员工间的超额登记不能抵消其他员工待发金额', () => {
  const base = { ...statement, checked: false, openIssues: 0, paidAmount: 0 }
  const data = [{ ...base, totalAmount: 100, paidAmount: 150 }, { ...base, id: 2, employeeId: 4, totalAmount: 200, paidAmount: 0 }, { ...base, id: 3, status: 'REVIEW', totalAmount: 9999 }]
  const summary = helpers.exports.summarize(data)
  assert.equal(summary.total, 300); assert.equal(summary.paid, 150); assert.equal(summary.remaining, 200); assert.equal(summary.overpaid, 1); assert.equal(summary.pending, 1)
})
test('同员工补差按期间抵扣，金额以分汇总避免小数误差', () => {
  const base = { ...statement, checked: false, openIssues: 0, paidAmount: 0 }
  const summary = helpers.exports.summarize([{ ...base, totalAmount: 0.1 }, { ...base, id: 2, totalAmount: 0.2 }, { ...base, id: 3, totalAmount: -0.1 }])
  assert.equal(summary.total, 0.2); assert.equal(summary.remaining, 0.2)
})
test('核对后被退回重新生成或再提异议时，不沿用旧核对标签', () => {
  const checked = helpers.exports.checked
  assert.equal(checked([{ id: 1, action: 'SUBMIT' }, { id: 2, action: 'CHECKED' }]), true)
  assert.equal(checked([{ id: 2, action: 'CHECKED' }, { id: 3, action: 'GENERATE' }]), false)
  assert.equal(checked([{ id: 2, action: 'CHECKED' }, { id: 3, action: 'ISSUE' }]), false)
})
test('详情默认只读，点击登记后才出现独立表单，筛选不改变月度汇总', async () => {
  const h = harness(); await tick(); await h.s.open(1)
  assert.equal(h.s.paymentVisible.value, false); h.s.openPayment(); assert.equal(h.s.paymentVisible.value, true)
  h.s.keyword.value = '不存在'; assert.equal(h.s.filteredRows.value.length, 0); assert.equal(h.s.summary.value.total, 400)
})
test('抽屉关闭后迟到详情不能重新写入旧员工信息', async () => {
  let resolve; const h = harness({ detail: () => new Promise(r => { resolve = r }) }); await tick()
  const job = h.s.open(1); h.s.closeDetail(); resolve({ statement, entries: [], paidAmount: 0, periodOutstanding: 400, openIssues: 0 }); await job
  assert.equal(h.s.selected.value, undefined)
})

test('没有工资单也显示员工，未生成金额不是零工资且只能进入生成表单', async () => {
  const h = harness({ workspace: async () => [] }, new Map(), async () => [{ id: 3, nickname: '王宁' }, { id: 4, nickname: '李悦' }]); await tick()
  assert.equal(h.s.filteredRows.value.length, 2)
  const row = h.s.filteredRows.value[0]; assert.equal(row.status, 'UNGENERATED'); assert.equal(row.totalAmount, null); assert.equal(row.id, null)
  h.s.filter.value = 'uncreated'; assert.equal(h.s.filteredRows.value.length, 2)
  h.s.openRow(row); assert.equal(h.s.employeeId.value, 3); assert.equal(h.s.generateVisible.value, true); assert.equal(h.s.selected.value, undefined)
  assert.equal(h.s.summary.value.total, 0); assert.equal(h.s.summary.value.pending, 0)
})
test('工资查询失败仍能加载员工下拉，但不能误判员工未生成工资', async () => {
  const h = harness({ workspace: async () => { throw Error('not deployed') } }, new Map(), async () => [{ id: 3, nickname: '王宁' }]); await tick()
  assert.equal(h.s.employees.value.length, 1); assert.equal(h.s.filteredRows.value.length, 0); assert.ok(h.s.error.value)
})
test('名录读取失败保留已有工资单并明确提示名单不完整', async () => {
  const h = harness({}, new Map(), async () => { throw Error('directory failed') }); await tick()
  assert.equal(h.s.filteredRows.value.length, 1); assert.ok(h.s.rosterWarning.value)
})
