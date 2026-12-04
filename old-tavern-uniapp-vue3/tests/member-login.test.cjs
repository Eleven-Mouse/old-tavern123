const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const ts = require('../../yshop-drink-vue3/node_modules/typescript')
const compiler = require('../../yshop-drink-vue3/node_modules/vue/compiler-sfc')
const root = path.resolve(__dirname, '..')
const read = file => fs.readFileSync(path.join(root, file), 'utf8')
function importsRemoved(source) {
  const parsed = ts.createSourceFile('login.js', source, ts.ScriptTarget.Latest, true, ts.ScriptKind.JS)
  for (const statement of [...parsed.statements].reverse()) {
    if (ts.isImportDeclaration(statement)) source = source.slice(0, statement.getStart(parsed)) + source.slice(statement.end)
  }
  return source.replace(/^export /gm, '')
}
function platform(source, target) {
  const active = [true]
  return source.split(/\r?\n/).filter(line => {
    const start = line.match(/#(ifdef|ifndef)\s+([\w-]+)/)
    if (start) { active.push(active.at(-1) && (start[1] === 'ifdef' ? start[2] === target : start[2] !== target)); return false }
    if (/#endif/.test(line)) { active.pop(); return false }
    return active.at(-1)
  }).join('\n')
}
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
function fixture({ target = 'MP-WEIXIN', agreement = true, wx, backend, sms, profile, uploadFail = false } = {}) {
  const storage = new Map([['tableInfo', { tableId: 7, sessionToken: 'valid-table' }]])
  if (agreement) storage.set('login-agreement-accepted', true)
  const calls = { wx: 0, backend: [], sms: [], mobile: [], navigation: [], notices: [], profile: [], uploads: [] }, events = {}
  const main = { SET_MEMBER: data => { main.member = data; storage.set('userinfo', data) }, SET_TOKEN: data => storage.set('accessToken', data), SET_OPENID: value => { main.openid = value } }
  const result = { accessToken: 'member-token', userInfo: { id: 7 }, openId: 'trusted-openid' }
  const context = vm.createContext({ ref, computed, Promise, setInterval: () => 1, clearInterval() {},
    onLoad: fn => { events.load = fn }, onUnmounted: fn => { events.unmount = fn }, useMainStore: () => main,
    getCurrentPages: () => [{ route: 'pages/menu/menu' }, { route: 'pages-user/login/login' }],
    isMobile: value => /^1\d{10}$/.test(value),
    userWechatCodeLogin: async payload => { calls.backend.push(payload); return backend ? backend(payload) : result },
    smsSend: async payload => { calls.sms.push(payload); return sms ? sms(payload) : true },
    userLogin: async payload => { calls.mobile.push(payload); return result },
    updateMemberProfile: async data => { calls.profile.push(data); return profile ? profile(data) : data },
    VUE_APP_UPLOAD_URL: 'https://upload.test/file',
    uni: { getStorageSync: key => storage.get(key), setStorageSync: (key, value) => storage.set(key, value), removeStorageSync: key => storage.delete(key),
      login: async () => { calls.wx += 1; return wx ? wx() : { code: 'fresh-code' } },
      uploadFile: options => { calls.uploads.push(options); if (uploadFail) options.fail(); else options.success({ statusCode: 200, data: JSON.stringify({ code: 0, data: 'uploaded-avatar.png' }) }) },
      navigateBack: () => calls.navigation.push('back'), reLaunch: data => calls.navigation.push(data.url), switchTab: data => calls.navigation.push(data.url), navigateTo() {},
      showToast: data => calls.notices.push(data.title), showModal: data => calls.notices.push(data.content) } })
  vm.runInContext(importsRemoved(read('utils/member-login.js')) + '\nglobalThis.auth={loginWithWechat,cancelWechatLogin,saveMemberLogin,returnAfterMemberLogin}', context)
  const page = compiler.parse(platform(read('pages-user/login/login.vue'), target)).descriptor.scriptSetup.content
  vm.runInContext(importsRemoved(page) + '\nglobalThis.page={mode,mobile,captcha,isChecked,error,busy,sending,seconds,chooseMode,toggleAgreement,submitWechat,submitMobile,getCaptcha,manualOrder,profileGuide,guideAvatar,guideNickname,guideBusy,confirmGuide,finishGuide}', context)
  return { context, auth: context.auth, page: context.page, storage, main, calls, events, result }
}

test('unaccepted agreement prevents login and sms; desk entry does not auto-check', async () => {
  const f = fixture({ agreement: false })
  f.events.load({ desk: '1' })
  assert.equal(f.page.isChecked.value, false)
  await assert.rejects(f.auth.loginWithWechat(), /勾选/)
  await f.page.submitWechat(); await f.page.getCaptcha()
  assert.equal(f.calls.wx, 0); assert.equal(f.calls.sms.length, 0)
})

test('concurrent startup and button calls share one fresh code request', async () => {
  const wait = deferred(), f = fixture({ wx: () => wait.promise })
  const first = f.auth.loginWithWechat(), second = f.auth.loginWithWechat()
  assert.equal(first, second); assert.equal(f.calls.wx, 1)
  wait.resolve({ code: 'fresh-code' }); await first
  assert.equal(f.calls.backend.length, 1)
  assert.deepEqual(JSON.parse(JSON.stringify(f.calls.backend[0])), { code: 'fresh-code' })
  assert.equal(f.storage.get('accessToken'), 'member-token')
  assert.equal(f.storage.get('tableInfo').sessionToken, 'valid-table')
})

test('failed WeChat login can retry with a new code and never sends sms automatically', async () => {
  let count = 0
  const f = fixture({ wx: () => { if (++count === 1) throw Error('微信暂不可用'); return { code: 'second-code' } } })
  f.page.isChecked.value = true
  await f.page.submitWechat(); assert.match(f.page.error.value, /微信暂不可用/)
  await f.page.submitWechat()
  assert.equal(f.calls.backend[0].code, 'second-code'); assert.equal(f.calls.sms.length, 0)
})

test('switching method discards a late WeChat response and preserves the table', async () => {
  const wait = deferred(), f = fixture({ backend: () => wait.promise })
  f.page.isChecked.value = true
  const job = f.page.submitWechat(); await new Promise(resolve => setImmediate(resolve))
  f.page.chooseMode('mobile'); wait.resolve(f.result); await job
  assert.equal(f.storage.get('accessToken'), undefined); assert.equal(f.calls.navigation.length, 0)
  assert.equal(f.storage.get('tableInfo').tableId, 7); assert.equal(f.calls.sms.length, 0)
})

test('identity change during a pending request cannot overwrite the newer login', async () => {
  const wait = deferred(), f = fixture({ backend: () => wait.promise })
  const job = f.auth.loginWithWechat(); await new Promise(resolve => setImmediate(resolve))
  f.storage.set('accessToken', 'newer-member'); wait.resolve(f.result)
  await assert.rejects(job, /身份已变化/)
  assert.equal(f.storage.get('accessToken'), 'newer-member')
})

test('H5 defaults to voluntary sms and sends neither openid nor an automatic WeChat request', async () => {
  const f = fixture({ target: 'H5' })
  assert.equal(f.page.mode.value, 'mobile'); assert.equal(f.calls.wx, 0)
  f.page.mobile.value = '13800000001'; f.page.captcha.value = '123456'; f.page.isChecked.value = true
  await f.page.submitMobile()
  assert.deepEqual(JSON.parse(JSON.stringify(f.calls.mobile[0])), { mobile: '13800000001', code: '123456', from: 'h5' })
  assert.equal(f.storage.get('tableInfo').tableId, 7); assert.equal(f.calls.navigation[0], 'back')
})

test('failed sms request remains retryable and manual ordering never requests a code', async () => {
  const f = fixture({ sms: () => { throw Error('通道暂不可用') } })
  f.page.chooseMode('mobile'); f.page.mobile.value = '13800000001'; f.page.isChecked.value = true
  await f.page.getCaptcha()
  assert.match(f.page.error.value, /通道暂不可用/); assert.equal(f.page.seconds.value, 0); assert.equal(f.page.sending.value, false)
  f.page.manualOrder(); assert.equal(f.calls.sms.length, 1)
  assert.match(f.calls.notices.at(-1), /人工点单/)
})

test('unmount cancels login and a successful return restores the original business path', async () => {
  const wait = deferred(), f = fixture({ backend: () => wait.promise })
  f.page.isChecked.value = true
  const job = f.page.submitWechat(); await new Promise(resolve => setImmediate(resolve))
  f.events.unmount(); wait.resolve(f.result); await job
  assert.equal(f.storage.get('accessToken'), undefined)
  f.storage.set('member-login-return', '/pages-order/detail/detail?id=1')
  f.auth.returnAfterMemberLogin()
  assert.equal(f.calls.navigation[0], '/pages-order/detail/detail?id=1')
})

test('withdrawing agreement cancels an in-flight login and removes persisted consent', async () => {
  const wait = deferred(), f = fixture({ backend: () => wait.promise })
  f.page.isChecked.value = true
  const job = f.page.submitWechat(); await new Promise(resolve => setImmediate(resolve))
  f.page.toggleAgreement(); wait.resolve(f.result); await job
  assert.equal(f.page.isChecked.value, false)
  assert.equal(f.storage.get('login-agreement-accepted'), undefined)
  assert.equal(f.storage.get('accessToken'), undefined)
})

test('资料未完整时展示引导，跳过和旧设备标记均不影响下次补充', async () => {
  const f = fixture()
  f.page.isChecked.value = true
  await f.page.submitWechat()
  assert.equal(f.page.profileGuide.value, true)
  assert.equal(f.calls.navigation.length, 0)
  assert.equal(f.storage.get('wechat-profile-guided'), undefined)
  f.page.finishGuide()
  assert.equal(f.calls.navigation[0], 'back')
  const f2 = fixture()
  f2.storage.set('wechat-profile-guided', true)
  f2.page.isChecked.value = true
  await f2.page.submitWechat()
  assert.equal(f2.page.profileGuide.value, true)
  assert.equal(f2.calls.navigation.length, 0)
})

test('仅缺头像或昵称也展示引导，完整资料直接返回原流程', async () => {
  for (const info of [
    { id: 7, nickname: '阿约' },
    { id: 7, nickname: '微信用户', avatar: 'existing.png' },
    { id: 7, nickname: '  ', avatar: 'existing.png' }
  ]) {
    const f = fixture()
    f.result.userInfo = info
    f.page.isChecked.value = true
    await f.page.submitWechat()
    assert.equal(f.page.profileGuide.value, true)
    assert.equal(f.page.guideNickname.value, info.nickname === '阿约' ? '阿约' : '')
  }
  const f = fixture()
  f.result.userInfo = { id: 7, nickname: '阿约', avatar: 'existing.png' }
  f.page.isChecked.value = true
  await f.page.submitWechat()
  assert.equal(f.page.profileGuide.value, false)
  assert.equal(f.calls.navigation[0], 'back')
})

test('只补昵称保留已有头像，补全后再次登录不再提示', async () => {
  const f = fixture()
  f.result.userInfo = { id: 7, nickname: '微信用户', avatar: 'existing.png' }
  f.page.isChecked.value = true
  await f.page.submitWechat()
  f.page.guideNickname.value = '阿约'
  await f.page.confirmGuide()
  assert.equal(f.calls.uploads.length, 0)
  assert.deepEqual(JSON.parse(JSON.stringify(f.calls.profile[0])), { nickname: '阿约' })
  assert.equal(f.main.member.avatar, 'existing.png')
  f.result.userInfo = f.main.member
  await f.page.submitWechat()
  assert.equal(f.page.profileGuide.value, false)
})

test('confirming the guide uploads avatar, saves nickname, then enters', async () => {
  const f = fixture()
  f.page.isChecked.value = true
  await f.page.submitWechat()
  f.page.guideAvatar.value = 'wxfile://avatar.png'
  f.page.guideNickname.value = '阿约'
  await f.page.confirmGuide()
  assert.equal(f.calls.uploads.length, 1)
  assert.deepEqual(JSON.parse(JSON.stringify(f.calls.profile[0])), { avatar: 'uploaded-avatar.png', nickname: '阿约' })
  assert.equal(f.calls.navigation[0], 'back')
})

test('仅补头像不重新提交已有昵称', async () => {
  const f = fixture()
  f.result.userInfo = { id: 7, nickname: '阿约' }
  f.page.isChecked.value = true
  await f.page.submitWechat()
  f.page.guideAvatar.value = 'wxfile://avatar.png'
  await f.page.confirmGuide()
  assert.deepEqual(JSON.parse(JSON.stringify(f.calls.profile[0])), { avatar: 'uploaded-avatar.png' })
  assert.equal(f.main.member.nickname, '阿约')
})

test('资料保存失败不污染会员资料，可重试保存并继续原桌台流程', async () => {
  let attempts = 0
  const f = fixture({ profile: () => { if (++attempts === 1) throw Error('保存失败'); return true } })
  f.result.userInfo = { id: 7, nickname: '微信用户' }
  f.storage.set('member-login-return', '/pages/menu/menu?scene=t%3Dvalid-table')
  f.page.isChecked.value = true
  await f.page.submitWechat()
  f.page.guideNickname.value = '阿约'
  await f.page.confirmGuide()
  assert.equal(f.main.member.nickname, '微信用户')
  assert.equal(f.page.profileGuide.value, true)
  assert.equal(f.page.guideBusy.value, false)
  assert.equal(f.calls.navigation.length, 0)
  await f.page.confirmGuide()
  assert.equal(f.main.member.nickname, '阿约')
  assert.equal(f.calls.navigation[0], '/pages/menu/menu?scene=t%3Dvalid-table')
  assert.equal(f.storage.get('tableInfo').tableId, 7)
})

test('guide save failure keeps the dialog retryable without blocking manual skip', async () => {
  const f = fixture({ uploadFail: true })
  f.page.isChecked.value = true
  await f.page.submitWechat()
  f.page.guideAvatar.value = 'wxfile://avatar.png'
  await f.page.confirmGuide()
  assert.equal(f.page.profileGuide.value, true)
  assert.equal(f.page.guideBusy.value, false)
  assert.match(f.calls.notices.at(-1), /重试/)
  f.page.finishGuide()
  assert.equal(f.calls.navigation[0], 'back')
})
