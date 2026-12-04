const test = require('node:test'), assert = require('node:assert/strict'), fs = require('node:fs'), path = require('node:path'), vm = require('node:vm'), ts = require('typescript')
const { ref, computed, watch, reactive } = require('vue'), compiler = require('vue/compiler-sfc')
const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/salary/attendance/RealtimeAttendance.vue'), 'utf8')
const descriptor = compiler.parse(source).descriptor
const executable = ts.transpileModule(descriptor.scriptSetup.content.replace(/^import .*$/gm, '') + '\nglobalThis.s={employeeRows,active,records,busy,loaded,error,feedback,start,finish,load}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const tick = () => new Promise(resolve => setImmediate(resolve))
function harness(overrides = {}, storage = new Map(), confirm = async () => {}) {
  const calls = { start: [], finish: [] }; let unmount
  const props = reactive({ shopId: 1, query: { period: 'month' }, enabled: true, employees: [{ id: 3, nickname: '王宁' }] })
  const context = { ref, computed, watch, defineProps: () => props, defineEmits: () => () => {}, onBeforeUnmount: fn => unmount = fn,
    useUserStore: () => ({ getUser: { id: 8 } }), useMessage: () => ({ confirm }), crypto: { randomUUID: () => `request-${storage.size + 1}` },
    localStorage: { getItem: key => storage.get(key), setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) },
    ShiftApi: { active: async () => [], start: async data => { calls.start.push(data); return { id: 1, employeeId: data.employeeId, startTime: '2026-10-27 18:00:00' } }, finish: async (...args) => { calls.finish.push(args); return { endTime: '2026-10-28 02:00:00' } }, ...overrides },
    WorkApi: { getAttendance: async () => [] } }
  vm.runInNewContext(executable, context)
  return { s: context.s, calls, storage, unmount: () => unmount(), props }
}
test('上班仅提交员工与幂等编号，不提交客户端日期时间', async () => {
  const h = harness(); await tick(); await h.s.start(3)
  assert.deepEqual(Object.keys(h.calls.start[0]).sort(), ['employeeId', 'requestId']); assert.equal(h.storage.size, 0); assert.match(h.s.feedback.value, /18:00:00/)
})
test('上班响应丢失后刷新页面重试沿用原编号', async () => {
  const storage = new Map(); let request
  const one = harness({ start: async data => { request = data; throw Error('timeout') } }, storage); await tick(); await one.s.start(3); assert.equal(storage.size, 1)
  const two = harness({}, storage); await tick(); await two.s.start(3)
  assert.equal(two.calls.start[0].requestId, request.requestId); assert.equal(storage.size, 0)
})
test('在岗员工不能重复上班，读取在岗失败时不能登记', async () => {
  const one = harness({ active: async () => [{ id: 9, employeeId: 3 }] }); await tick(); await one.s.start(3); assert.equal(one.calls.start.length, 0)
  const two = harness({ active: async () => { throw Error('offline') } }); await tick(); await two.s.start(3); assert.equal(two.calls.start.length, 0); assert.ok(two.s.error.value)
})
test('下班只提交原班次和版本，取消不登记，重复点击不重复提交', async () => {
  const cancelled = harness({}, new Map(), async () => { throw Error('cancel') }); await tick(); await cancelled.s.finish({ id: 9, employeeId: 3, version: 2 }); assert.equal(cancelled.calls.finish.length, 0)
  let resolve; const modal = new Promise(r => resolve = r), h = harness({}, new Map(), () => modal); await tick()
  const row = { id: 9, employeeId: 3, version: 2 }; const first = h.s.finish(row); await h.s.finish(row); resolve(); await first
  assert.deepEqual(JSON.parse(JSON.stringify(h.calls.finish)), [[9, 2]])
})
test('运行中的班次不受历史日期筛选影响，离开页面后不发送迟到确认', async () => {
  let resolve; const modal = new Promise(r => resolve = r), h = harness({ active: async () => [{ id: 9, employeeId: 3 }] }, new Map(), () => modal)
  await tick(); h.props.query = { startDate: '2026-01-01', endDate: '2026-01-02', period: 'range' }; await tick(); assert.equal(h.s.active.value.length, 1)
  const first = h.s.finish({ id: 9, employeeId: 3, version: 0 }); h.unmount(); resolve(); await first; assert.equal(h.calls.finish.length, 0)
})
test('实时页面SFC通过编译且没有实际上下班日期时间输入控件', () => {
  assert.ok(compiler.compileScript(descriptor, { id: 'realtime-attendance', inlineTemplate: true }).content)
  assert.doesNotMatch(descriptor.template.content, /el-date-picker|el-time-picker|startClock|endClock/)
  assert.match(source, /rates-only/)
})


test('员工名录全部铺表，无出勤员工保留，名录外在岗员工仍有下班入口', async () => {
  const h = harness({ active: async () => [{ id: 9, employeeId: 3, startTime: '2026-10-27 18:00:00' }, { id: 10, employeeId: 99, startTime: '2026-10-26 18:00:00' }] }); await tick()
  h.props.employees = [{ id: 3, nickname: '王宁' }, { id: 4, nickname: '李悦' }]
  const rows = h.s.employeeRows.value
  assert.deepEqual(JSON.parse(JSON.stringify(rows.map(row => row.employeeId))), [3, 4, 99])
  assert.equal(rows[0].shift.id, 9); assert.equal(rows[1].shift, undefined); assert.equal(rows[1].employeeName, '李悦'); assert.equal(rows[2].shift.id, 10)
})

test('直接操作员工行，上班下班后该行切换状态，未改接口和幂等逻辑', async () => {
  let shifts = []
  const h = harness({ active: async () => shifts, start: async data => { shifts = [{ id: 9, employeeId: data.employeeId, version: 0, startTime: '2026-10-27 18:00:00' }]; return shifts[0] }, finish: async () => { shifts = []; return { endTime: '2026-10-28 02:00:00' } } })
  await tick(); await h.s.start(h.s.employeeRows.value[0].employeeId); assert.equal(h.s.employeeRows.value[0].shift.id, 9)
  await h.s.finish(h.s.employeeRows.value[0].shift); assert.equal(h.s.employeeRows.value[0].shift, undefined)
})
