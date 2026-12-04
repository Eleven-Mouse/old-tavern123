const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { ref } = require('vue')
const compiler = require('vue/compiler-sfc')
const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/salary/ProductionReview.vue'), 'utf8')
const parsed = compiler.parse(source)
const code = ts.transpileModule(parsed.descriptor.scriptSetup.content.replace(/^import .*$/gm, '') + '\nglobalThis.subject={rows,load,select,submit,selected,unitName,reason,error,feedback,editing}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const tick = () => new Promise(resolve => setImmediate(resolve))
const row = { event: { id: 4, makerId: 3, quantity: 2, unitName: null }, employeeName: '员工甲', title: '酒', issues: ['出品单位缺失'], sourceVersion: 'a'.repeat(64), completedTime: '2026-10-27 20:00', businessDate: '2026-10-27', correctedBusinessDate: '2026-10-27' }
function harness(overrides = {}, identity = 8, permissions = ['order:production-cups:correct']) {
  let mounted, unmount; const submitted = [], emitted = []
  const context = { ref, defineProps: () => ({ employeeId: 3, employeeName: '员工甲', month: '2026-10' }),
    defineEmits: () => name => emitted.push(name), useUserStore: () => ({ getUser: { id: identity }, getPermissions: permissions }),
    onMounted: fn => { mounted = fn }, onBeforeUnmount: fn => { unmount = fn }, crypto: { randomUUID: () => 'request-1' },
    ReviewApi: { getProductionDetails: async () => [row], correctProduction: async (id, data) => submitted.push({ id, ...data }), ...overrides } }
  vm.runInNewContext(code, context); mounted()
  return { s: context.subject, submitted, emitted, unmount: () => unmount() }
}
test('抽屉加载员工营业月异常并按明确依据提交更正', async () => {
  let query
  const h = harness({ getProductionDetails: async params => { query = params; return [row] } }); await tick()
  assert.equal(query.makerId, 3); assert.equal(query.startDate, '2026-10-01'); assert.equal(query.endDate, '2026-10-31')
  h.s.select(row); await h.s.submit(); assert.equal(h.submitted.length, 0)
  h.s.unitName.value = '杯'; h.s.reason.value = '核对原始点单'; await h.s.submit()
  assert.equal(h.submitted.length, 1); assert.equal(h.submitted[0].id, 4); assert.equal(h.submitted[0].sourceVersion, row.sourceVersion)
  assert.equal(h.submitted[0].unitName, '杯'); assert.deepEqual(h.emitted, ['corrected']); assert.equal(h.s.editing.value, false)
})
test('有权限可核对本人记录，没有权限不能提交，失败保留明细', async () => {
  const own = harness({}, 3); await tick(); own.s.select(row); own.s.unitName.value = '杯'; own.s.reason.value = '核对原单'; await own.s.submit()
  assert.equal(own.submitted.length, 1)
  const forbidden = harness({}, 8, []); await tick(); forbidden.s.select(row); forbidden.s.unitName.value = '杯'; forbidden.s.reason.value = '核对原单'; await forbidden.s.submit()
  assert.equal(forbidden.submitted.length, 0)
  const h = harness({ correctProduction: async () => { throw Error('timeout') } }); await tick()
  h.s.select(row); h.s.unitName.value = '杯'; h.s.reason.value = '核对原单'; await h.s.submit()
  assert.equal(h.s.editing.value, true); assert.match(h.s.error.value, /结果待核对/)
})
test('明细查询失败不沿用旧记录，页面关闭后忽略迟到结果', async () => {
  let fail = false
  const h = harness({ getProductionDetails: async () => { if (fail) throw Error('offline'); return [row] } }); await tick()
  assert.equal(h.s.rows.value.length, 1); fail = true; await h.s.load(); assert.equal(h.s.rows.value.length, 0); assert.match(h.s.error.value, /读取失败/)
  let resolve; const later = harness({ getProductionDetails: () => new Promise(r => { resolve = r }) }); later.unmount(); resolve([row]); await tick(); assert.equal(later.s.rows.value.length, 0)
})
test('核对抽屉和工资入口通过Vue模板编译且点击不触发工资行操作', () => {
  assert.deepEqual(parsed.errors, []); assert.ok(compiler.compileScript(parsed.descriptor, { id: 'review', inlineTemplate: true }).content)
  const parent = fs.readFileSync(path.join(__dirname, '../src/views/mall/salary/PayrollStatements.vue'), 'utf8')
  assert.match(parent, /@click\.stop="reviewEmployee/); assert.match(parent, /<ProductionReview/)
})
