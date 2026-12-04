const test = require('node:test'), assert = require('node:assert/strict'), fs = require('node:fs'), path = require('node:path'), vm = require('node:vm'), ts = require('typescript')
const { ref, reactive, computed } = require('vue'), compiler = require('vue/compiler-sfc'), dayjs = require('dayjs')
const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/salary/attendance/index.vue'), 'utf8')
const descriptor = compiler.parse(source).descriptor
const executable = ts.transpileModule(descriptor.scriptSetup.content.replace(/^import .*$/gm, '') + '\nglobalThis.s={profileRows,profiles,profilesLoaded,profileVisible,profilePreset,profileFeedback,draft,openProfile,saveProfile,error,load}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const tick = () => new Promise(resolve => setImmediate(resolve))
function harness(overrides = {}) {
  let mount; const calls = [], warnings = []
  const context = { ref, reactive, computed, defineProps: () => ({}), onMounted: fn => mount = fn,
    formatDate: (date, format) => dayjs(date).format(format || 'YYYY-MM-DD HH:mm:ss'), useMessage: () => ({ warning: text => warnings.push(text) }),
    getSimpleUserList: async () => [{ id: 3, nickname: '王宁' }, { id: 4, nickname: '李悦' }],
    request: { get: async () => ({ shopId: 1, policy: { effectiveFrom: '2020-01-01 06:00:00' } }) },
    Api: { profiles: async () => [
      { employeeId: 3, effectiveFrom: '2020-01-01', hourlyPay: true, cupBonus: false },
      { employeeId: 3, effectiveFrom: '2099-01-01', hourlyPay: true, cupBonus: true }
    ], addProfile: async data => calls.push(data), ...overrides } }
  vm.runInNewContext(executable, context); mount()
  return { s: context.s, calls, warnings }
}
test('计薪项目按员工铺表，区分当前和待生效，未设置员工保留', async () => {
  const h = harness(); await tick(); const rows = h.s.profileRows.value
  assert.equal(rows.length, 2); assert.equal(rows[0].current.cupBonus, false); assert.equal(rows[0].next.cupBonus, true); assert.equal(rows[1].current, undefined)
  h.s.openProfile(3); assert.equal(h.s.draft.employeeId, 3); assert.equal(h.s.draft.effectiveFrom, '2099-01-02'); assert.equal(h.s.profilePreset.value, 'bartender')
})
test('预设项目只发送原有合法布尔组合，不从角色推断资格', async () => {
  const h = harness(); await tick(); h.s.openProfile(4)
  h.s.profilePreset.value = 'reward'; assert.equal(h.s.draft.hourlyPay, false); assert.equal(h.s.draft.cupBonus, false)
  h.s.profilePreset.value = 'bartender'; assert.equal(h.s.draft.hourlyPay, true); assert.equal(h.s.draft.cupBonus, true)
  h.s.draft.reason = '  担任主调  '; await h.s.saveProfile()
  assert.equal(h.calls[0].employeeId, 4); assert.equal(h.calls[0].reason, '担任主调'); assert.equal(h.s.profileVisible.value, false)
})
test('同日或更早生效被拦截，失败保留固定员工和填写内容', async () => {
  const h = harness({ addProfile: async () => { throw Error('frozen month') } }); await tick(); h.s.openProfile(3)
  h.s.draft.effectiveFrom = '2099-01-01'; h.s.draft.reason = '调整'; await h.s.saveProfile(); assert.equal(h.calls.length, 0); assert.ok(h.warnings.length)
  h.s.draft.effectiveFrom = '2099-01-02'; await h.s.saveProfile(); assert.equal(h.s.profileVisible.value, true); assert.equal(h.s.draft.employeeId, 3); assert.equal(h.s.draft.reason, '调整'); assert.ok(h.s.error.value)
})
test('配置读取失败不把未知状态当成未设置，页面模板符合Vue语法', async () => {
  const h = harness({ profiles: async () => { throw Error('offline') } }); await tick(); assert.equal(h.s.profilesLoaded.value, false)
  h.s.openProfile(3); assert.equal(h.s.profileVisible.value, false)
  assert.ok(compiler.compileScript(descriptor, { id: 'payroll-settings', inlineTemplate: true }).content)
  assert.doesNotMatch(descriptor.template.content, /EmployeeSelect/)
})
