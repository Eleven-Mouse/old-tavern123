const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm')
const { ref, reactive, computed } = require('vue')
const compiler = require('vue/compiler-sfc'), ts = require('typescript')
const root = path.resolve(__dirname, '../..'), token = 'abcdefghijklmnopqrst'
const read = file => fs.readFileSync(path.join(root, file), 'utf8')
const roster = { exports: {} }
vm.runInNewContext(ts.transpileModule(read('yshop-drink-vue3/src/views/mall/salary/employeeRoster.ts'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText, roster)
const defer = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { promise, resolve } }
function platform(source, name) {
  const stack = [true]
  return source.split(/\r?\n/).filter(line => {
    const start = line.match(/#(ifdef|ifndef)\s+([\w-]+)/)
    if (start) { const match = start[2] === name; stack.push(stack.at(-1) && (start[1] === 'ifdef' ? match : !match)); return false }
    if (/#endif/.test(line)) { stack.pop(); return false }
    return stack.at(-1)
  }).join('\n')
}
const script = (file, name = 'H5') => compiler.parse(platform(read(file), name)).descriptor.scriptSetup.content.replace(/^import .*$/gm, '')
function customer(overrides = {}, name = 'MP-WEIXIN') {
  const storage = { 'login-agreement-accepted': true }, calls = { auth: [], preview: [], bind: [], nav: [], loginNav: [] }, events = {}, store = {}
  const context = { ref, useMainStore: () => store, onLoad: fn => { events.load = fn }, onUnload: fn => { events.unload = fn },
    loginWithWechat: async () => { calls.auth.push({ code: 'wx-code' }); storage.accessToken = 'member-token'; store.token = 'member-token'; store.member = { id: 7 } }, cancelWechatLogin() {},
    myAttribution: async () => ({ bound: false }), previewAttribution: async t => { calls.preview.push(t); return { employeeName: '员工3', expiresAt: '2026-10-21 23:00:00' } },
    bindAttribution: async t => { calls.bind.push(t); return { bound: true, employeeName: '员工3' } },
    uni: { getStorageSync: key => storage[key], setStorageSync: (k, v) => { storage[k] = v }, login: async () => ({ code: 'wx-code' }), showModal: options => options.success?.({ confirm: true }), switchTab: data => calls.nav.push(data.url), navigateTo: data => calls.loginNav.push(data.url), scanCode() {} }, ...overrides }
  vm.runInNewContext(script('yshop-drink-uniapp-vue3/pages-user/attribution/index.vue', name) + '\nglobalThis.page={token,preview,owner,busy,error,parseToken,check,confirmBinding,continueOrder}', context)
  return { s: context.page, storage, calls, events, context }
}
test('顾客引导码兼容微信scene、扫码path和手动码，不接受员工ID', () => {
  const { s } = customer()
  assert.equal(s.parseToken('i=' + token), token)
  assert.equal(s.parseToken('pages-user/attribution/index?scene=i%3D' + token), token)
  assert.equal(s.parseToken(token), token); assert.equal(s.parseToken('staffId=3'), '')
})
test('微信登录不请求手机号；预览不绑定，明确确认后才绑定', async () => {
  const { s, calls } = customer(); s.token.value = token; await s.check()
  assert.equal(JSON.stringify(calls.auth[0]), '{"code":"wx-code"}'); assert.equal(calls.bind.length, 0); assert.equal(s.preview.value.employeeName, '员工3')
  await s.confirmBinding(); assert.equal(calls.bind[0], token); assert.equal(s.owner.value.bound, true)
})
test('已有永久归属不重新预览或抢绑', async () => {
  const { s, calls } = customer({ myAttribution: async () => ({ bound: true, employeeName: '原员工' }) }); s.token.value = token; await s.check()
  assert.equal(s.owner.value.employeeName, '原员工'); assert.equal(calls.preview.length, 0); await s.confirmBinding(); assert.equal(calls.bind.length, 0)
})
test('确认弹窗期间身份变化不能将旧确认发给新会员', async () => {
  const f = customer(); f.s.token.value = token; await f.s.check(); let answer
  f.context.uni.showModal = options => { answer = options.success }
  const job = f.s.confirmBinding(); f.storage.accessToken = 'another-member'; answer({ confirm: true }); await job
  assert.equal(f.calls.bind.length, 0)
})
test('H5未登录进入自愿短信页并保留归属返回位置，仍可跳过绑定点单', async () => {
  const { s, calls, storage } = customer({}, 'H5'); s.token.value = token; await s.check()
  assert.match(s.error.value, /手机号验证码登录/); assert.match(s.error.value, /不愿提供手机号也可跳过绑定继续点单/); assert.equal(calls.auth.length, 0)
  assert.deepEqual(calls.loginNav, ['/pages-user/login/login'])
  assert.match(storage['member-login-return'], /pages-user\/attribution\/index\?token=/)
  s.continueOrder(); assert.deepEqual(calls.nav, ['/pages/menu/menu'])
})
test('登录期间离开页面不会覆盖其他登录态', async () => {
  const pending = defer(), f = customer({ loginWithWechat: () => pending.promise }); f.s.token.value = token; const job = f.s.check()
  await Promise.resolve(); f.events.unload(); pending.resolve({ accessToken: 'late-token' }); await job; assert.equal(f.storage.accessToken, undefined)
})
test('客户可选绑定API遇401只清理匹配凭据，不跳手机号页或清理新身份', async () => {
  const storage = { accessToken: 'old' }; let request
  const context = { VUE_APP_API_URL: 'http://mock/app-api', uni: { getStorageSync: k => storage[k], removeStorageSync: k => delete storage[k], request: options => { request = options } } }
  const source = read('yshop-drink-uniapp-vue3/api/attribution.js').replace(/^import .*$/gm, '').replace(/export /g, '')
  vm.runInNewContext(source + '\nglobalThis.api={myAttribution}', context)
  let job = context.api.myAttribution(); storage.accessToken = 'new'; request.success({ statusCode: 401, data: { code: 401 } }); await assert.rejects(job); assert.equal(storage.accessToken, 'new')
  job = context.api.myAttribution(); request.success({ statusCode: 401, data: { code: 401 } }); await assert.rejects(job); assert.equal(storage.accessToken, undefined)
})
function performance(overrides = {}, permissions = ['*:*:*'], directory = async () => []) {
  let mount, unmount; const calls = { queries: [], exports: [] }
  const context = { ...roster.exports, getSimpleUserList: directory, resolveReportShop: async () => ({ shopId: 1 }), ref, reactive, computed, onMounted: fn => { mount = fn }, onBeforeUnmount: fn => { unmount = fn }, useUserStore: () => ({ getPermissions: permissions }), useMessage: () => ({ error() {} }), download: { excel() {} }, Api: {
    getAttributionReport: async q => { calls.queries.push(q); return { startDate: '2026-10-01', endDate: '2026-10-21', employees: [], lines: [] } }, getMemberPerformance: async () => [], exportAttributionReport: async q => { calls.exports.push(q); return 'xlsx' }, ...overrides } }
  const input = script('yshop-drink-vue3/src/views/mall/salary/server-commission/CustomerPerformance.vue') + '\nglobalThis.page={form,view,data,applied,changed,load,exportCurrent,money,error,employeeRows,rosterWarning,memberPerformance,memberTotal}'
  vm.runInNewContext(ts.transpileModule(input, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, context)
  context.page.form.shopId = 1
  return { s: context.page, calls, mount: () => mount(), unmount: () => unmount() }
}
test('归属筛选传员工和日期，导出沿用查询条件并区分汇总明细', async () => {
  const { s, calls } = performance(); Object.assign(s.form, { shopId: 1, employeeId: 3, dates: ['2026-10-01', '2026-10-21'] }); await s.load()
  await s.exportCurrent(); assert.equal(calls.exports[0].view, 'summary'); assert.equal(calls.exports[0].employeeId, 3)
  s.view.value = 'detail'; await s.exportCurrent(); assert.equal(calls.exports[1].view, 'detail')
  s.form.employeeId = 4; await s.exportCurrent(); assert.equal(calls.exports.length, 2); assert.equal(s.money(null), '未知')
})
test('会员办理与退款使用相同筛选，独立累计净业绩', async () => {
  let selected
  const f = performance({ getMemberPerformance: async q => { selected = q; return [{ amount: 200 }, { amount: -50 }] } })
  f.s.form.employeeId = 3; await f.s.load()
  assert.equal(selected.employeeId, 3); assert.equal(f.s.memberTotal.value, 150)
  assert.equal(f.s.memberPerformance.value.length, 2)
})
test('归属报表失败清空结果及导出，旧请求和卸载响应不覆盖新查询', async () => {
  const a = defer(), b = defer(); let n = 0; const f = performance({ getAttributionReport: () => (++n === 1 ? a.promise : b.promise) })
  const one = f.s.load(), two = f.s.load(); b.resolve({ employees: [{ employeeId: 4 }] }); await two; a.resolve({ employees: [{ employeeId: 3 }] }); await one
  assert.equal(f.s.data.value.employees[0].employeeId, 4)
  const failed = performance({ getAttributionReport: async () => { throw Error('network') } }); await failed.s.load(); await failed.s.exportCurrent(); assert.equal(failed.s.data.value, undefined); assert.equal(failed.calls.exports.length, 0)
})

test('无归属消费也按员工名录展示零业绩，不生成虚构消费明细', async () => {
  const f = performance({}, ['*:*:*'], async () => [{ id: 3, nickname: '王宁' }, { id: 4, nickname: '李悦' }]); await f.s.load()
  assert.equal(f.s.employeeRows.value.length, 2); assert.equal(f.s.employeeRows.value[0].employeeName, '王宁'); assert.equal(f.s.employeeRows.value[0].amount, 0)
  assert.equal(f.s.employeeRows.value[0].hasPerformance, false); assert.equal(f.s.data.value.lines.length, 0)
  f.s.form.employeeId = 4; await f.s.load(); assert.equal(f.s.employeeRows.value.length, 1); assert.equal(f.s.employeeRows.value[0].employeeId, 4)
})
test('仅查询不能导出，无查询权限不发请求', async () => {
  const f = performance({}, ['customer:attribution:query']); await f.s.load(); await f.s.exportCurrent(); assert.equal(f.calls.exports.length, 0)
  const no = performance({}, []); no.mount(); assert.equal(no.calls.queries.length, 0)
})
test('员工页面只向服务端请求本人引导码，身份变化不展示旧码', async () => {
  const pending = defer(), identity = { value: 'staff-3' }; let show
  const context = { ref, onShow: fn => { show = fn }, onHide() {}, onUnload() {}, setInterval: () => 1, clearInterval() {}, staffIssueCustomerInvitation: () => pending.promise, staffCustomerInvitationCode: async () => 'png', uni: { getStorageSync: () => identity.value } }
  vm.runInNewContext(script('yshop-drink-staff-uniapp-vue3/pages/member/invite.vue') + '\nglobalThis.page={generate,invitation,image}', context)
  show(); const job = context.page.generate(); identity.value = 'staff-4'; pending.resolve({ token, expiresAt: '2026-10-21 23:00:00' }); await job; assert.equal(context.page.invitation.value, null)
})
test('新增页面均注册，顾客/员工H5与小程序SFC编译通过，后台按客户业绩和社媒奖励展示', () => {
  for (const file of ['yshop-drink-uniapp-vue3/pages-user/attribution/index.vue', 'yshop-drink-staff-uniapp-vue3/pages/member/invite.vue', 'yshop-drink-staff-uniapp-vue3/pages/member/find.vue', 'yshop-drink-uniapp-vue3/pages/mine/mine.vue', 'yshop-drink-vue3/src/views/mall/salary/server-commission/CustomerPerformance.vue', 'yshop-drink-vue3/src/views/mall/salary/server-commission/index.vue']) {
    for (const name of ['H5', 'MP-WEIXIN']) { const descriptor = compiler.parse(platform(read(file), name)).descriptor; assert.ok(compiler.compileScript(descriptor, { id: file, inlineTemplate: true }).content) }
  }
  const customerPages = JSON.parse(read('yshop-drink-uniapp-vue3/pages.json')); assert.ok(customerPages.subPackages.find(p => p.root === 'pages-user').pages.some(p => p.path === 'attribution/index'))
  assert.ok(JSON.parse(read('yshop-drink-staff-uniapp-vue3/pages.json')).pages.some(p => p.path === 'pages/member/invite'))
  assert.match(read('yshop-drink-vue3/src/views/mall/salary/server-commission/index.vue'), /客户业绩/)
})


test('后台入口去掉手填门店后，首次查询和导出自动关联本店', async () => {
  const f = performance(); f.s.form.shopId = undefined
  await f.s.load(); await f.s.exportCurrent()
  assert.equal(f.calls.queries[0].shopId, 1)
  assert.equal(f.calls.exports[0].shopId, 1)
})
