const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { ref, reactive, watch, computed } = require('vue')
const compiler = require('vue/compiler-sfc')
const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/order/analysis/WorkAttendancePanel.vue'), 'utf8')
const descriptor = compiler.parse(source).descriptor
const executable = ts.transpileModule(descriptor.scriptSetup.content.replace(/^import .*$/gm, '') + '\nglobalThis.subject={draft,times,rate,busy,error,records,load,save,saveRate,edit,confirm,history,enable,startTime,endTime,durationText,applicableRate,filteredRecords,keyword,statusFilter,feedback,startDate,startClock,endDate,endClock,rateRows,ratesLoaded,openRate,rateVisible}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const tick = () => new Promise(resolve => setImmediate(resolve))
function harness(overrides = {}, enabled = true, confirm = async () => {}) {
  const calls = { saved: [], confirmed: [], rates: [], activated: [], updates: [], warnings: [] }; let unmount
  const props = reactive({ shopId: 1, enabled, effectiveFrom: '2026-10-21 12:00:00', query: { period: 'month' } })
  const context = { ref, reactive, watch, computed, formatDate: date => require('dayjs')(date).format('YYYY-MM-DD HH:mm:ss'), defineProps: () => props, defineEmits: () => value => calls.updates.push(value), onBeforeUnmount: fn => { unmount = fn }, useMessage: () => ({ warning: text => calls.warnings.push(text), confirm }), Api: {
    getRates: async () => [], getAttendance: async () => [], getHistory: async () => [],
    activate: async id => calls.activated.push(id), addRate: async data => calls.rates.push(data),
    saveAttendance: async data => calls.saved.push(data), confirmAttendance: async (id, data) => calls.confirmed.push({ id, ...data }), ...overrides
  } }
  vm.runInNewContext(executable, context)
  return { s: context.subject, calls, props, unmount: () => unmount() }
}
test('管理员登记实际时间和原因，不发送自填时薪或员工打卡位置', async () => {
  const { s, calls } = harness(); await tick()
  await s.save(); assert.equal(calls.saved.length, 0)
  s.draft.employeeId = 3; s.draft.reason = '实际出勤'; s.times.value = ['2026-10-21 18:00:00', '2026-10-22 02:00:00']
  await s.save(); assert.equal(calls.saved[0].employeeId, 3); assert.equal(calls.saved[0].endTime, '2026-10-22 02:00:00'); assert.equal('hourlyRate' in calls.saved[0], false); assert.equal('latitude' in calls.saved[0], false)
  assert.equal(calls.updates.length, 1)
})

test('分开填写跨天起止时间，显示实际时长并按上班时刻匹配时薪', async () => {
  const { s } = harness({ getRates: async () => [
    { employeeId: 3, effectiveFrom: '2026-10-01 06:00:00', hourlyRate: 30 },
    { employeeId: 3, effectiveFrom: '2026-10-22 06:00:00', hourlyRate: 40 }
  ] }); await tick(); s.draft.employeeId = 3
  s.startTime.value = '2026-10-21 18:00:00'; s.endTime.value = '2026-10-22 02:00:00'
  assert.match(s.durationText.value, /8.00/); assert.equal(s.applicableRate.value.hourlyRate, 30)
})

test('错误时间禁止提交，保存成功立即刷新列表；失败保留已填内容', async () => {
  let fail = false, saved = false
  const { s, calls } = harness({ saveAttendance: async data => { if (fail) throw Error('offline'); saved = true; calls.saved.push(data) }, getAttendance: async () => saved ? [{ id: 9, employeeId: 3, status: 0 }] : [] })
  await tick(); s.draft.employeeId = 3; s.times.value = ['2026-10-21 18:00:00', '2026-10-21 02:00:00']; await s.save(); assert.equal(calls.saved.length, 0)
  s.times.value = ['2026-10-21 18:00:00', '2026-10-22 02:00:00']; fail = true; await s.save()
  assert.equal(s.draft.employeeId, 3); assert.equal(s.times.value[1], '2026-10-22 02:00:00')
  fail = false; await s.save(); assert.equal(s.records.value[0].id, 9); assert.match(s.feedback.value, /待确认/); assert.equal(s.statusFilter.value, 'pending')
})

test('未来未完成出勤不能提交，取消确认不发送确认请求', async () => {
  const { s, calls } = harness({}, true, async () => { throw Error('cancel') }); await tick()
  s.draft.employeeId = 3; s.times.value = ['2099-10-21 18:00:00', '2099-10-22 02:00:00']; await s.save(); assert.equal(calls.saved.length, 0)
  await s.confirm({ id: 8, employeeId: 3, startTime: '2026-10-21 18:00:00', endTime: '2026-10-21 23:00:00', version: 1 }); assert.equal(calls.confirmed.length, 0)
})

test('员工姓名与确认状态可组合筛选，清空筛选能恢复全部记录', async () => {
  const { s, props } = harness({ getAttendance: async () => [{ id: 1, employeeId: 3, status: 0 }, { id: 2, employeeId: 3, status: 1 }, { id: 3, employeeId: 4, status: 0 }] }); await tick()
  props.employees = [{ id: 3, nickname: '王宁' }, { id: 4, nickname: '李悦' }]
  s.keyword.value = '王'; s.statusFilter.value = 'pending'; assert.equal(s.filteredRecords.value.length, 1); assert.equal(s.filteredRecords.value[0].id, 1)
  s.keyword.value = ''; s.statusFilter.value = 'all'; assert.equal(s.filteredRecords.value.length, 3)
})

test('时薪设置和确认其他记录不清空正在填写的出勤；修改已存记录需要重新填写原因', async () => {
  const { s } = harness(); await tick(); s.draft.employeeId = 3; s.times.value = ['2026-10-21 18:00:00', '2026-10-22 02:00:00']
  s.rate.employeeId = 3; s.rate.hourlyRate = 30; await s.saveRate(); assert.equal(s.draft.employeeId, 3)
  await s.confirm({ id: 8, employeeId: 4, startTime: '2026-10-21 18:00:00', endTime: '2026-10-21 23:00:00', version: 1 }); assert.equal(s.times.value[1], '2026-10-22 02:00:00')
  s.edit({ id: 8, employeeId: 3, startTime: new Date('2026-10-21 18:00:00').getTime(), endTime: new Date('2026-10-21 23:00:00').getTime(), version: 1 }); assert.equal(s.draft.reason, ''); assert.equal(s.times.value[0], '2026-10-21 18:00:00')
})
test('修改已有出勤携带版本，确认动作不伪造员工身份', async () => {
  const { s, calls } = harness(); await tick()
  const row = { id: 8, shopId: 1, employeeId: 3, startTime: '2026-10-21 18:00:00', endTime: '2026-10-21 23:00:00', version: 4, reason: '旧原因' }
  s.edit(row); assert.equal(s.draft.reason, ''); s.draft.reason = '补正下班时间'; await s.save()
  assert.equal(calls.saved[0].expectedVersion, 4); assert.equal(calls.saved[0].id, 8)
  await s.confirm(row); assert.equal(calls.confirmed[0].expectedVersion, 4); assert.equal(calls.confirmed[0].shopId, 1)
})
test('重复确认点击只发起一个请求，失败可重试且不报成功', async () => {
  let reject; const pending = new Promise((_, r) => { reject = r }); const { s, calls } = harness({ confirmAttendance: () => pending }); await tick()
  const job = s.confirm({ id: 8, version: 0 }); await s.confirm({ id: 8, version: 0 }); assert.equal(s.busy.value, true)
  reject(Error('conflict')); await job; assert.equal(s.busy.value, false); assert.ok(s.error.value); assert.equal(calls.updates.length, 0)
})
test('明确启用新版后才登记，时薪使用独立生效时间', async () => {
  const { s, calls } = harness({}, false); await s.enable(); assert.deepEqual(calls.activated, [1])
  s.rate.employeeId = 3; s.rate.hourlyRate = 25; await s.saveRate(); assert.equal(calls.rates[0].effectiveFrom, '2026-10-21 12:00:00')
})
test('切店和卸载后迟到响应不能显示前门店出勤', async () => {
  let resolve; const pending = new Promise(r => { resolve = r }); const { s, props, unmount } = harness({ getAttendance: () => pending });
  props.shopId = 2; await tick(); unmount(); resolve([{ employeeId: 99 }]); await tick(); assert.equal(s.records.value.length, 0)
})
test('实际管理组件编译通过，父页面使用新版接口并按管理权限显示入口', () => {
  assert.ok(compiler.compileScript(descriptor, { id: 'work-attendance', inlineTemplate: true }).content)
  const parent = fs.readFileSync(path.join(__dirname, '../src/views/mall/order/analysis/ReportWorkspace.vue'), 'utf8')
  assert.match(parent, /salary:attendance:manage/); assert.match(parent, /WorkApi.getPayrollReport/); assert.doesNotMatch(parent, /封顶后试算|每晚基础200元/)
  assert.doesNotMatch(source, /getLocation|latitude|longitude|scanCode/)
})


test('日期和时间可按任意顺序选择，跨天拼接后仍使用原接口格式；清空任一项不可提交', async () => {
  const { s, calls } = harness(); await tick(); s.draft.employeeId = 3
  s.startClock.value = '18:30:00'; s.startDate.value = '2026-10-21'
  s.endDate.value = '2026-10-22'; s.endClock.value = '02:15:00'
  assert.equal(s.times.value[0], '2026-10-21 18:30:00'); assert.match(s.durationText.value, /7.75/)
  s.startClock.value = ''; await s.save(); assert.equal(calls.saved.length, 0)
  s.startClock.value = '18:30:00'; s.endDate.value = ''; await s.save(); assert.equal(calls.saved.length, 0)
  s.endDate.value = '2026-10-22'; await s.save(); assert.equal(calls.saved[0].endTime, '2026-10-22 02:15:00')
})


test('时薪按员工铺表，当前和待生效标准分开，打开设置后员工固定', async () => {
  const { s, props } = harness({ getRates: async () => [
    { employeeId: 3, effectiveFrom: '2020-01-01 06:00:00', hourlyRate: 30 },
    { employeeId: 3, effectiveFrom: '2099-01-01 06:00:00', hourlyRate: 40 },
    { employeeId: 99, effectiveFrom: '2020-01-01 06:00:00', hourlyRate: 20 }
  ] }); await tick(); props.employees = [{ id: 3, nickname: '王宁' }, { id: 4, nickname: '李悦' }]
  assert.equal(s.rateRows.value.length, 3); assert.equal(s.rateRows.value[0].current.hourlyRate, 30); assert.equal(s.rateRows.value[0].next.hourlyRate, 40)
  assert.equal(s.rateRows.value[1].current, undefined)
  s.openRate(3); assert.equal(s.rate.employeeId, 3); assert.equal(s.rate.hourlyRate, 40); assert.equal(s.rate.effectiveFrom, '2099-01-01 06:00:01'); assert.equal(s.rateVisible.value, true)
})

test('时薪设置拒绝覆盖已有或待生效标准，失败保留编辑内容', async () => {
  const { s, calls } = harness({ getRates: async () => [{ employeeId: 3, effectiveFrom: '2020-01-01 06:00:00', hourlyRate: 30 }], addRate: async () => { throw Error('offline') } }); await tick()
  s.openRate(3); s.rate.effectiveFrom = '2020-01-01 06:00:00'; await s.saveRate(); assert.equal(calls.rates.length, 0); assert.ok(calls.warnings.length)
  s.rate.effectiveFrom = '2099-01-01 06:00:00'; s.rate.hourlyRate = 40; await s.saveRate(); assert.equal(s.rateVisible.value, true); assert.equal(s.rate.hourlyRate, 40); assert.ok(s.error.value)
})
