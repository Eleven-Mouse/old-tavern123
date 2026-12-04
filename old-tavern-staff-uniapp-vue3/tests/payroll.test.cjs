const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const compiler = require('../../yshop-drink-vue3/node_modules/vue/compiler-sfc')
const source = fs.readFileSync(path.join(__dirname, '../pages/payroll/index.vue'), 'utf8')
const descriptor = compiler.parse(source).descriptor
const executable = descriptor.scriptSetup.content.replace(/^import .*$/gm, '') + '\nglobalThis.subject={refresh,open,feedback,rows,detail,reason,error,memberPerformance,memberPerformanceLoaded,memberTotal}'
const tick = () => new Promise(resolve => setImmediate(resolve))
function harness(overrides = {}) {
  let show, hide, token = 'employee-a'; const calls = []
  const c = { ref, computed, uni: { getStorageSync: () => token }, onShow: fn => { show = fn }, onHide: fn => { hide = fn }, onUnload: () => {}, staffPayrollList: async () => [], staffPayrollPerformance: async () => ({ employees: [] }), staffMemberPerformance: async () => [], staffPayrollDetail: async id => ({ statement: { id, version: 2, snapshot: '{}' }, entries: [] }), staffPayrollFeedback: async (...args) => calls.push(args), ...overrides }
  vm.runInNewContext(executable, c)
  return { s: c.subject, show, hide, calls, changeIdentity: () => { token = 'employee-b' } }
}
test('会员业绩按服务端本人结果汇总，离开页面后清除', async () => {
  let params
  const h = harness({ staffMemberPerformance: async data => { params = data; return [{ amount: 200 }, { amount: -50 }] } })
  h.show(); await tick()
  assert.equal('employeeId' in params, false); assert.equal(h.s.memberTotal.value, 150); assert.equal(h.s.memberPerformanceLoaded.value, true)
  h.hide(); assert.equal(h.s.memberPerformance.value.length, 0); assert.equal(h.s.memberPerformanceLoaded.value, false)
})
test('员工反馈仅携带工资单版本与说明，不发送自选员工ID', async () => {
  const h = harness(); h.show(); await tick(); await h.s.open(1); h.s.reason.value = '工时需要核对'; await h.s.feedback(true)
  assert.equal(h.calls.length, 1); assert.equal(h.calls[0][0], 1); assert.equal(h.calls[0][2].version, 2); assert.equal('employeeId' in h.calls[0][2], false)
})
test('退出页面和切换身份后迟到响应不能显示原员工工资', async () => {
  let resolve; const pending = new Promise(r => { resolve = r }); const h = harness({ staffPayrollDetail: () => pending }); h.show(); await tick()
  const job = h.s.open(1); h.hide(); h.changeIdentity(); resolve({ statement: { id: 1 }, entries: [] }); await job
  assert.equal(h.s.detail.value, undefined); assert.equal(h.s.rows.value.length, 0)
})
test('员工页面注册并通过实际Vue模板编译', () => {
  assert.ok(compiler.compileScript(descriptor, { id: 'staff-payroll', inlineTemplate: true }).content)
  const pages = JSON.parse(fs.readFileSync(path.join(__dirname, '../pages.json'), 'utf8')); assert.ok(pages.pages.some(p => p.path === 'pages/payroll/index'))
})
