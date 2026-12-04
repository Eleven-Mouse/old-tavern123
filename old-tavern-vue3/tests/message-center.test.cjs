const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('vue')
const { parse } = require('vue/compiler-sfc')
const ts = require('typescript')

function setup(permissions, overrides = {}) {
  const file = path.join(__dirname, '../src/layout/components/Message/src/Message.vue')
  const source = parse(fs.readFileSync(file, 'utf8')).descriptor.scriptSetup.content
    .replace(/^import .*$/gm, '').replace('import.meta.env.VITE_BASE_URL', "'http://localhost'")
  const calls = { reminders: 0, paths: [] }
  const context = {
    ref, computed, watch() {}, onMounted() {}, defineOptions() {}, useIntervalFn() {},
    useRouter: () => ({ push: value => calls.paths.push(value) }), useRoute: () => ({ fullPath: '/' }),
    useUserStore: () => ({ permissions }), getAccessToken: () => 'token',
    useWebSocket: () => ({ data: ref(null) }),
    NotifyMessageApi: { getUnreadNotifyMessageCount: async () => 2, getUnreadNotifyMessageList: async () => [{ id: 1 }] },
    ReminderApi: { unreadCount: async () => { calls.reminders++; return 1 }, page: async () => ({ list: [{ id: 3 }] }) },
    ...overrides
  }
  vm.runInNewContext(ts.transpileModule(source + '\nglobalThis.s={loadNotice,loadReminders,goList,activeName,unreadCount,reminderCount,noticeError,reminderError,list,reminders}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, context)
  return { ...context.s, calls }
}

test('两类未读消息独立加载并跳转，查看不修改已读状态', async () => {
  const s = setup(['order:dine-order:query'])
  await s.loadNotice(); await s.loadReminders()
  assert.equal(s.unreadCount.value, 2); assert.equal(s.reminderCount.value, 1)
  assert.equal(s.list.value[0].id, 1); assert.equal(s.reminders.value[0].id, 3)
  s.goList(); s.activeName.value = 'reminder'; s.goList()
  assert.equal(s.calls.paths[0].name, 'MyNotifyMessage')
  assert.equal(s.calls.paths[1], '/store/operation-reminder')
})

test('没有查询权限时不请求运营提醒，加载失败不显示空消息', async () => {
  const s = setup([], { NotifyMessageApi: { getUnreadNotifyMessageCount: async () => { throw Error('offline') }, getUnreadNotifyMessageList: async () => [] } })
  await s.loadReminders(); await s.loadNotice()
  assert.equal(s.calls.reminders, 0); assert.equal(s.reminderCount.value, null)
  assert.equal(s.noticeError.value, true); assert.equal(s.unreadCount.value, null)
})
