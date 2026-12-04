const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('vue')
const { parse } = require('vue/compiler-sfc')
const ts = require('typescript')
const tick = () => new Promise(resolve => setImmediate(resolve))
const defer = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
function picker(api = {}, permission = true, storage = new Map()) {
  const source = parse(fs.readFileSync(path.resolve(__dirname, '../src/views/mall/member/user/MemberTagPicker.vue'), 'utf8')).descriptor.scriptSetup.content.replace(/^import .*$/gm, '')
  const calls = [], events = []
  const context = { ref, computed, crypto: require('node:crypto').webcrypto, checkPermi: () => permission, checkRole: () => permission,
    useUserStore: () => ({ getUser: { id: 9 } }), defineExpose() {}, defineEmits: () => event => events.push(event),
    useMessage: () => ({ warning() {}, success() {} }), sessionStorage: { getItem: key => storage.get(key), setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) },
    TagApi: { getTagCatalog: async () => [{ id: 1, name: '常客', enabled: true, version: 4 }, { id: 2, name: '历史标签', enabled: false, version: 0 }, { id: 3, name: '停用', enabled: false, version: 0 }],
      getTagSelection: async () => ({ tagIds: [1, 2], version: 5 }), bindMemberTags: async data => calls.push(JSON.parse(JSON.stringify(data))), ...api } }
  const script = ts.transpileModule(source + '\nglobalThis.picker={open,load,save,close,selectedIds,options,pending,visible,error,saving,memberId}', { compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS } }).outputText
  vm.runInNewContext(script, context)
  return { s: context.picker, calls, events, storage }
}
test('只能选预设标签，停用标签仅保留已有绑定，保存使用读取时的版本', async () => {
  const { s, calls } = picker()
  await s.open(7, '会员')
  assert.equal(JSON.stringify(s.options.value.map(x => x.id)), '[1,2]')
  s.selectedIds.value = [1, 1]
  await s.save()
  assert.equal(JSON.stringify(calls[0].tagIds), '[1]')
  assert.equal(calls[0].version, 5)
  assert.equal(calls[0].tagVersions[1], 4)
  assert.equal(calls[0].memberId, 7)
})
test('读取失败不能误清空；保存期间防重复提交', async () => {
  let fail = true
  const wait = defer(), calls = []
  const { s } = picker({ getTagSelection: async () => { if (fail) throw Error(); return { version: 3, tagIds: [1] } }, bindMemberTags: data => { calls.push(data); return wait.promise } })
  await s.open(1, '会员'); await s.save(); assert.equal(calls.length, 0)
  fail = false; await s.load(); const saving = s.save(); await s.save(); assert.equal(calls.length, 1)
  wait.resolve(); await saving; assert.equal(s.visible.value, false)
})
test('未知结果保留原请求，重试不更改会员或标签，刷新后可恢复', async () => {
  const storage = new Map(), calls = []; let fail = true
  const api = { bindMemberTags: async data => { calls.push(JSON.stringify(data)); if (fail) throw Error('断网') } }
  const { s } = picker(api, true, storage)
  await s.open(1, '会员一'); s.selectedIds.value = [1]; await s.save()
  let closed = false; s.close(() => { closed = true }); assert.equal(closed, false)
  await s.open(2, '会员二'); assert.equal(s.memberId.value, 1)
  const { s: restored } = picker(api, true, storage)
  await restored.open(1, '会员一'); assert.ok(restored.pending.value)
  restored.selectedIds.value = [2]; fail = false; await restored.save()
  assert.equal(calls[0], calls[1]); assert.equal(storage.size, 0)
})
test('快速切换不会串会员，权限不足不发写请求', async () => {
  const wait = defer()
  const { s, calls } = picker({ getTagSelection: id => id === 1 ? wait.promise : Promise.resolve({ version: 4, tagIds: [2] }) }, false)
  const first = s.open(1, '一'); const second = s.open(2, '二'); await second
  wait.resolve({ version: 0, tagIds: [1] }); await first; await tick()
  assert.equal(JSON.stringify(s.selectedIds.value), '[2]')
  await s.save(); assert.equal(calls.length, 0)
})
test('明确版本冲突后要求重新读取，不循环重发过期版本', async () => {
  const { s } = picker({ bindMemberTags: async () => { throw 'error' } })
  await s.open(1, '会员'); await s.save()
  assert.equal(s.pending.value, undefined); assert.equal(s.error.value, true)
  await s.load(); assert.equal(s.error.value, false)
})
