const test = require('node:test'), assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm')
const { ref, reactive, computed } = require('vue'), compiler = require('vue/compiler-sfc'), ts = require('typescript')
const root = path.resolve(__dirname, '../..'), read = p => fs.readFileSync(path.join(root, p), 'utf8')
const staffFile = 'yshop-drink-staff-uniapp-vue3/pages/social-reward/index.vue'
const adminFile = 'yshop-drink-vue3/src/views/mall/salary/server-commission/SocialReward.vue'
const script = p => {
  let source = compiler.parse(read(p)).descriptor.scriptSetup.content
  const parsed = ts.createSourceFile(p, source, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
  for (const statement of [...parsed.statements].reverse()) {
    if (ts.isImportDeclaration(statement)) source = source.slice(0, statement.getStart(parsed)) + source.slice(statement.end)
  }
  return source
}
const defer = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { promise, resolve } }
function staff(overrides = {}) {
  const store = { staffAccessToken: 'staff-3' }, events = {}, calls = { submissions: [], uploads: [], previews: [] }
  const context = { ref, onShow: fn => events.show = fn, onHide: fn => events.hide = fn, onUnload: fn => events.unload = fn,
    socialActivities: async () => [{ id: 1, title: '活动', rewardAmount: 10, requirements: '截图' }], socialRecords: async () => [],
    socialUpload: async file => { calls.uploads.push(file); return { id: 9, fileUrl: 'https://files.test/proof.png' } },
    socialSubmit: async data => { calls.submissions.push(data); return 1 }, socialDetail: async () => ({ submission: { requirements: '原要求' }, fileUrl: 'https://files.test/proof.png' }),
    uni: { getStorageSync: k => store[k], showModal: o => o.success({ confirm: true }), showToast() {}, previewImage: o => calls.previews.push(o), chooseImage: o => { events.choose = o } }, ...overrides }
  vm.runInNewContext(script(staffFile) + '\nglobalThis.s={activities,records,selected,proof,note,error,busy,loading,refresh,selectActivity,choose,submit,showRecord}', context)
  return { s: context.s, events, calls, store, context }
}
function admin(permissions = ['*:*:*'], overrides = {}) {
  const calls = { reports: [], exports: [], reviews: [], saves: [] }, events = {}, context = { getSimpleUserList: async () => [], resolveReportShop: async () => ({ shopId: 1 }), ref, reactive, computed,
    useUserStore: () => ({ getPermissions: permissions }), onMounted: fn => events.mount = fn, onBeforeUnmount: fn => events.unmount = fn,
    useMessage: () => ({ error: e => calls.error = e, confirm: async () => {} }), download: { excel: () => {} },
    Api: { getActivities: async () => [], getReport: async q => { calls.reports.push(q); return { employees: [], lines: [] } },
      saveActivity: async data => { calls.saves.push(data) }, getDetail: async id => ({ submission: { id, status: 0, requirements: '原要求' }, fileUrl: 'https://files.test/proof.png' }),
      review: async (id, data) => calls.reviews.push({ id, data }), exportReport: async q => { calls.exports.push(q); return 'xlsx' }, ...overrides } }
  vm.runInNewContext(ts.transpileModule(script(adminFile) + '\nglobalThis.s={form,data,applied,changed,view,error,activities,load,exportCurrent,openDetail,detail,reason,decide,editActivity,editing,activityDates,save}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, context)
  context.s.form.shopId = 1
  return { s: context.s, calls, events }
}
test('员工先选择活动和上传截图，确认后仅提交证据ID，不允许传奖励金额或员工ID', async () => {
  const f = staff(); await f.events.show(); await f.s.refresh(); f.s.selectActivity(f.s.activities.value[0]); f.s.choose()
  await f.events.choose.success({ tempFilePaths: ['local.png'], tempFiles: [{ size: 10 }] }); f.events.choose.complete(); await f.s.submit()
  assert.equal(f.calls.uploads.length, 1); assert.equal(f.calls.submissions.length, 1)
  assert.deepEqual(Object.keys(f.calls.submissions[0]).sort(), ['activityId', 'evidenceId', 'note']); assert.equal(f.calls.submissions[0].evidenceId, 9)
})
test('选择图片触发隐藏与返回时不丢失活动，超过5MB不上传', async () => {
  const f = staff(); f.events.show(); await f.s.refresh(); f.s.selectActivity(f.s.activities.value[0]); f.s.choose(); f.events.hide(); f.events.show()
  assert.equal(f.s.selected.value.id, 1); await f.events.choose.success({ tempFilePaths: ['large.png'], tempFiles: [{ size: 6 * 1024 * 1024 }] })
  f.events.choose.complete(); assert.equal(f.calls.uploads.length, 0); assert.match(f.s.error.value, /5MB/)
})
test('员工取消确认不提交，重复点击不会重复发请求', async () => {
  const f = staff(); f.events.show(); await f.s.refresh(); f.s.selectActivity(f.s.activities.value[0]); f.s.proof.value = { id: 9 }
  f.context.uni.showModal = o => o.success({ confirm: false }); await f.s.submit(); assert.equal(f.calls.submissions.length, 0)
  const wait = defer(); f.context.socialSubmit = async data => { f.calls.submissions.push(data); await wait.promise }
  f.context.uni.showModal = o => o.success({ confirm: true }); const first = f.s.submit(); await Promise.resolve(); await f.s.submit(); wait.resolve(); await first; assert.equal(f.calls.submissions.length, 1)
})
test('员工确认过程中切换身份或离开页面，不提交原账号记录', async () => {
  for (const mode of ['identity', 'unload']) {
    const f = staff(), modal = defer(); f.events.show(); await f.s.refresh(); f.s.selectActivity(f.s.activities.value[0]); f.s.proof.value = { id: 9 }
    f.context.uni.showModal = o => modal.promise.then(o.success); const job = f.s.submit()
    if (mode === 'identity') f.store.staffAccessToken = 'staff-4'; else f.events.unload()
    modal.resolve({ confirm: true }); await job; assert.equal(f.calls.submissions.length, 0)
  }
})
test('上传迟到结果不会写回离开的页面', async () => {
  const pending = defer(), f = staff({ socialUpload: () => pending.promise }); f.events.show(); await f.s.refresh(); f.s.selectActivity(f.s.activities.value[0]); f.s.choose()
  const uploading = f.events.choose.success({ tempFilePaths: ['local.png'] }); f.events.unload(); pending.resolve({ id: 9 }); await uploading; assert.equal(f.s.proof.value, undefined)
})
test('独立上传API正确传递multipart鉴权，账号切换的迟到401不清理新凭据', async () => {
  const storage = { staffAccessToken: 'old' }; let request
  const c = { process: { env: { NODE_ENV: 'development' } }, uni: { getStorageSync: k => storage[k], removeStorageSync: k => delete storage[k], uploadFile: o => request = o, request: o => request = o } }
  vm.runInNewContext(read('yshop-drink-staff-uniapp-vue3/api/social-reward.js').replace(/export /g, '') + '\nglobalThis.api={socialUpload,socialSubmit}', c)
  const first = c.api.socialUpload('local.png'); assert.equal(request.name, 'file'); assert.equal(request.header.Authorization, 'Bearer old'); assert.ok(request.url.endsWith('/staff/social-reward/evidence'))
  storage.staffAccessToken = 'new'; request.success({ statusCode: 401, data: '{"code":401}' }); await assert.rejects(first); assert.equal(storage.staffAccessToken, 'new')
  const second = c.api.socialSubmit({ activityId: 1 }); request.success({ statusCode: 401, data: { code: 401 } }); await assert.rejects(second); assert.equal(storage.staffAccessToken, undefined)
})
test('旧账号上传结束不会解除新账号上传中的禁用状态', async () => {
  const old = defer(), next = defer(); let number = 0
  const f = staff({ socialUpload: () => ++number === 1 ? old.promise : next.promise })
  f.events.show(); await f.s.refresh(); f.s.selectActivity(f.s.activities.value[0]); f.s.choose()
  const first = f.events.choose.success({ tempFilePaths: ['old.png'] }); f.events.choose.complete()
  f.store.staffAccessToken = 'staff-4'; f.events.show(); await f.s.refresh(); f.s.selectActivity(f.s.activities.value[0]); f.s.choose()
  const second = f.events.choose.success({ tempFilePaths: ['new.png'] }); f.events.choose.complete()
  old.resolve({ id: 1 }); await first; assert.equal(f.s.busy.value, true); assert.equal(f.s.proof.value, undefined)
  next.resolve({ id: 2 }); await second; assert.equal(f.s.busy.value, false); assert.equal(f.s.proof.value.id, 2)
})
test('管理员按已查询快照导出汇总和明细，修改条件后禁止导出', async () => {
  const f = admin(); f.s.view.value = 'summary'; await f.s.load(); await f.s.exportCurrent(); assert.equal(f.calls.exports[0].view, 'summary')
  f.s.view.value = 'detail'; await f.s.exportCurrent(); assert.equal(f.calls.exports[1].view, 'detail')
  f.s.form.status = 1; await f.s.exportCurrent(); assert.equal(f.calls.exports.length, 2)
})
test('查询失败清空旧奖励，迟到查询不能覆盖新筛选', async () => {
  const slow = defer(); let number = 0
  const f = admin(['*:*:*'], { getReport: async () => ++number === 1 ? slow.promise : { employees: [{ employeeId: 4 }], lines: [] } })
  const first = f.s.load(); f.s.form.employeeId = 4; await f.s.load(); slow.resolve({ employees: [{ employeeId: 3 }], lines: [] }); await first; assert.equal(f.s.data.value.employees[0].employeeId, 4)
  const broken = admin(['*:*:*'], { getReport: async () => { throw Error() } }); broken.s.data.value = { employees: [{}] }; await broken.s.load(); assert.equal(broken.s.data.value, undefined); assert.ok(broken.s.error.value)
})
test('管理员审核先查证据，驳回必填原因，修改查询后禁止审核', async () => {
  const f = admin(); await f.s.load(); await f.s.openDetail(1); await f.s.decide(false); assert.equal(f.calls.reviews.length, 0)
  f.s.reason.value = '截图不完整'; await f.s.decide(false); assert.equal(f.calls.reviews.length, 1); assert.equal(f.calls.reviews[0].data.reason, '截图不完整')
  await f.s.openDetail(2); f.s.form.shopId = 2; await f.s.decide(true); assert.equal(f.calls.reviews.length, 1)
})
test('活动保存带原版本，查询和活动管理权限独立', async () => {
  const f = admin(['social:reward:activity']); await f.s.load(); assert.equal(f.calls.reports.length, 0)
  f.s.editActivity({ id: 1, title: '活动', requirements: '要求', rewardAmount: 10, enabled: true, startDate: '2026-10-21', endDate: '2026-10-22', version: 2 }); await f.s.save()
  assert.equal(f.calls.saves[0].expectedVersion, 2); await f.s.exportCurrent(); assert.equal(f.calls.exports.length, 0)
  const readonly = admin(['social:reward:query']); await readonly.s.load(); await readonly.s.exportCurrent(); assert.equal(readonly.calls.exports.length, 0)
})
test('新增后台与员工组件可解析编译，路由和独立API已注册', () => {
  for (const file of [staffFile, adminFile, 'yshop-drink-vue3/src/views/mall/salary/server-commission/index.vue']) {
    const { descriptor, errors } = compiler.parse(read(file)); assert.deepEqual(errors, []); compiler.compileScript(descriptor, { id: file })
    assert.deepEqual(compiler.compileTemplate({ source: descriptor.template.content, filename: file, id: file }).errors, [])
  }
  const pages = JSON.parse(read('yshop-drink-staff-uniapp-vue3/pages.json')).pages
  assert.equal(pages.filter(p => p.path === 'pages/social-reward/index').length, 1)
  assert.match(read('yshop-drink-staff-uniapp-vue3/pages/workbench/index.vue'), /\/pages\/social-reward\/index/)
})


test('后台入口去掉手填门店后，首次查询和导出自动关联本店', async () => {
  const f = admin(); f.s.form.shopId = undefined
  await f.s.load(); await f.s.exportCurrent()
  assert.equal(f.calls.reports[0].shopId, 1)
  assert.equal(f.calls.exports[0].shopId, 1)
})
