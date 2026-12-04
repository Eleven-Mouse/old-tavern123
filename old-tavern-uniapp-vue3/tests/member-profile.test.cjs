const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), vm = require('node:vm'), path = require('node:path')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const ts = require('../../yshop-drink-vue3/node_modules/typescript')
function harness(save = async () => true) {
  const file = path.resolve(__dirname, '../pages-user/mine/userinfo.vue')
  let source = fs.readFileSync(file, 'utf8').match(/<script setup>([\s\S]*?)<\/script>/)[1]
  const parsed = ts.createSourceFile('profile.js', source, ts.ScriptTarget.Latest, true, ts.ScriptKind.JS)
  for (const statement of [...parsed.statements].reverse()) {
    if (ts.isImportDeclaration(statement)) source = source.slice(0, statement.getStart(parsed)) + source.slice(statement.end)
  }
  const original = { id: 7, nickname: '原昵称', birthday: '1995-01-02', avatar: 'https://example.test/original.png', mobile: '', createTime: 0 }
  let load
  const main = { member: { ...original }, token: 'verified-token', SET_MEMBER(data) { this.member = data } }
  const calls = []
  const scope = vm.createContext({ ref, computed, useMainStore: () => main, storeToRefs: () => ({ lang: ref('zh-cn') }),
    onLoad: fn => { load = fn }, onShow() {}, onUnload() {}, formatDateTime: () => 'formatted',
    userEdit: save, updateMemberProfile: async data => { calls.push(data); return save(data) },
    userGetUserInfo: async () => ({ ...original, nickname: '服务端昵称' }),
    smsSend() {}, bindMemberMobile() {}, bindMemberWechat() {}, VUE_APP_UPLOAD_URL: '',
    uni: { getStorageSync: () => 'verified-token', showToast() {}, showModal() {} }, console,
    setInterval: () => 1, clearInterval() {} })
  vm.runInContext(source + '\nglobalThis.profile = { member, save };', scope); load()
  return { main, profile: scope.profile, calls }
}
test('资料编辑与取消不污染全局，保存失败保留服务端已有资料', async () => {
  const h = harness(async () => { throw new Error('network failure') })
  h.profile.member.value.nickname = '未保存昵称'
  assert.equal(h.main.member.nickname, '原昵称')
  await h.profile.save()
  assert.equal(h.main.member.nickname, '原昵称')
  assert.equal(h.main.member.birthday, '1995-01-02')
})
test('资料保存只提交改动字段且不携带手机号，成功后刷新服务端资料', async () => {
  const h = harness()
  h.profile.member.value.nickname = '新昵称'
  await h.profile.save()
  assert.deepEqual(JSON.parse(JSON.stringify(h.calls[0])), { nickname: '新昵称' })
  assert.equal(h.main.member.nickname, '服务端昵称')
  assert.equal(h.main.member.createTime, 0)
})
