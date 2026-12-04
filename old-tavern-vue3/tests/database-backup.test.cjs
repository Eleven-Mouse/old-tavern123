const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { ref, computed } = require('vue')
const compiler = require('vue/compiler-sfc')
const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/store/system-setting/backup/index.vue'), 'utf8')
const descriptor = compiler.parse(source).descriptor
function harness(overrides = {}) {
  const hooks = {}, timers = new Map(), messages = [], calls = []
  let id = 0
  const api = { getList: async () => [], getStatus: async () => ({ enabled: true, running: false, retentionDays: 30, history: [] }),
    create: async () => { calls.push('backup') }, restore: async () => { calls.push('restore') }, ...overrides }
  const context = { ref, computed, Api: api, formatDate: value => value.toISOString(),
    useMessage: () => ({ success: value => messages.push(value) }), ElMessageBox: { prompt: async () => ({ value: '恢复' }) },
    onMounted: fn => { hooks.mount = fn }, onActivated: fn => { hooks.activate = fn },
    onDeactivated: fn => { hooks.deactivate = fn }, onBeforeUnmount: fn => { hooks.unmount = fn },
    setTimeout: fn => { timers.set(++id, fn); return id }, clearTimeout: id => timers.delete(id) }
  const script = descriptor.scriptSetup.content.replace(/^import .*$/gm, '')
  const executable = ts.transpileModule(script + '\nglobalThis.subject={start,stop,refresh,status,list,busy,createBackup,restoreBackup,lastSuccess,failure}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  vm.runInNewContext(executable, context)
  return { page: context.subject, hooks, timers, calls, messages }
}
const tick = () => new Promise(resolve => setImmediate(resolve))
test('备份页面SFC编译通过，恢复权限与校验边界明确，不展示虚构进度', () => {
  assert.ok(compiler.compileScript(descriptor, { id: 'backup', inlineTemplate: true }).content)
  assert.match(source, /system:backup:restore/); assert.match(source, /busy \|\| !row.verified/)
  assert.match(source, /整库覆盖风险/); assert.doesNotMatch(source, /el-progress|percentage/)
})
test('离开与停用缓存页面均清理轮询，重复激活不重复注册', async () => {
  const h = harness(); h.hooks.mount(); h.hooks.activate(); await tick()
  assert.equal(h.timers.size, 1); h.hooks.deactivate(); assert.equal(h.timers.size, 0)
  h.hooks.activate(); await tick(); assert.equal(h.timers.size, 1)
  h.hooks.unmount(); assert.equal(h.timers.size, 0)
})
test('运行中禁止重复备份和恢复，最近失败与最近成功分别展示', async () => {
  const h = harness(); h.page.status.value = { running: true, history: [
    { name: 'failed', status: 'FAILED', error: '超时' }, { name: 'good', status: 'SUCCESS', source: 'AUTO', deleted: false }
  ] }
  await h.page.createBackup(); await h.page.restoreBackup('good')
  assert.equal(h.calls.length, 0); assert.equal(h.page.failure.value.error, '超时'); assert.equal(h.page.lastSuccess.value.name, 'good')
})
test('备份失败不展示成功提示并解除按钮忙碌状态', async () => {
  const h = harness({ create: async () => { throw new Error('command failed') } })
  await assert.rejects(h.page.createBackup()); assert.equal(h.messages.length, 0); assert.equal(h.page.busy.value, false)
})
test('在途刷新后离开页面不会留下新轮询', async () => {
  let resolve
  const h = harness({ getStatus: () => new Promise(r => { resolve = r }) })
  h.hooks.mount(); h.hooks.deactivate(); resolve({ history: [] }); await tick()
  assert.equal(h.timers.size, 0)
})
