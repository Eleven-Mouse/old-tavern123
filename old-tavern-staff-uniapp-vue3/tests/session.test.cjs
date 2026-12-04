const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const flush = async () => { for (let i = 0; i < 8; i++) await Promise.resolve() }

const source = fs.readFileSync(path.join(__dirname, '../utils/session.js'), 'utf8')
  .replace('export function', 'function')

function harness({ route = 'pages/order/detail' } = {}) {
  const calls = { removed: 0, toasts: [], relaunches: [] }
  const pendingCompletes = []
  const uni = {
    removeStorageSync: () => { calls.removed++ },
    showToast: options => { calls.toasts.push(options.title) },
    // 模拟真实 reLaunch：complete 异步回调，需显式 settle 触发
    reLaunch: options => { calls.relaunches.push(options.url); pendingCompletes.push(options.complete) },
  }
  const context = vm.createContext({ uni, getCurrentPages: () => [{ route }] })
  const handleSessionExpired = vm.runInContext(source + '\nhandleSessionExpired', context)
  const settle = async () => { while (pendingCompletes.length) pendingCompletes.shift()?.(); await flush() }
  return { handleSessionExpired, settle, calls }
}

test('并发会话失效只清一次提示、只跳转一次登录页', async () => {
  const h = harness()
  h.handleSessionExpired(); h.handleSessionExpired(); h.handleSessionExpired()
  await flush()
  assert.equal(h.calls.relaunches.length, 1)
  assert.equal(h.calls.toasts.length, 1)
  assert.match(h.calls.toasts[0], /登录已失效/)
  assert.equal(h.calls.relaunches[0], '/pages/login/index')
  await h.settle()
})

test('每次失效仍清理 token，跳转完成后恢复单飞标志', async () => {
  const h = harness()
  h.handleSessionExpired(); h.handleSessionExpired(); await flush()
  assert.equal(h.calls.removed, 2)
  assert.equal(h.calls.relaunches.length, 1)
  await h.settle()
  h.handleSessionExpired(); await flush()
  assert.equal(h.calls.relaunches.length, 2)
  await h.settle()
})

test('已在登录页时不重复跳转，仍清理 token', async () => {
  const h = harness({ route: 'pages/login/index' })
  h.handleSessionExpired(); await flush()
  assert.equal(h.calls.relaunches.length, 0)
  assert.equal(h.calls.removed, 1)
})
