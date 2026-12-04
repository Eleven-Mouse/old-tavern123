const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')
const compiler = require('vue/compiler-sfc')
const defer = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
const setting = (shopId, boundary = '06:00') => ({ shopId, openingTime: '18:00', closingTime: '02:00', businessDayStart: boundary, orderReminderEnabled: true, backupReminderEnabled: true, currencyUnit: 'CNY', popupNotificationEnabled: true, smsNotificationEnabled: false, wechatNotificationEnabled: false })
for (const file of ['operation-setting/index.vue', 'system-setting/basic/index.vue']) {
  const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/store', file), 'utf8')
  const descriptor = compiler.parse(source).descriptor
  const script = descriptor.scriptSetup.content.replace(/^import .*$/gm, '')
  const executable = ts.transpileModule(script + '\nglobalThis.subject={form,load,submit,loading,saving,loadedShopId,loadError}', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  function harness(overrides = {}) {
    const calls = { save: [], codes: [], warnings: [], successes: [] }; let unmount
    const context = {
      ref, reactive, computed, useRouter: () => ({}), onMounted() {}, onBeforeUnmount: fn => { unmount = fn },
      useMessage: () => ({ warning: value => calls.warnings.push(value), success: value => calls.successes.push(value) }),
      Api: { getBusinessSchedule: async id => setting(id), saveBusinessSchedule: async data => { calls.save.push(data) }, ...overrides },
      PaymentCodeApi: { get: async id => 'merchant-' + id, save: async (id, code) => calls.codes.push({ id, code }) }
    }
    vm.runInNewContext(executable, context)
    return { s: context.subject, calls, unmount: () => unmount() }
  }
  test(`${file}：统一06:00；旧分界只读兼容且营业时间支持跨午夜`, async () => {
    const { s, calls } = harness({ getBusinessSchedule: async id => setting(id, '04:30') })
    assert.equal(s.form.businessDayStart, '06:00'); s.form.shopId = 1; await s.load()
    assert.equal(s.form.businessDayStart, '06:00'); await s.submit()
    assert.equal(calls.save[0].openingTime, '18:00'); assert.equal(calls.save[0].closingTime, '02:00'); assert.equal(calls.save[0].businessDayStart, '06:00')
  })
  test(`${file}：快速切换门店忽略旧响应`, async () => {
    const first = defer(), second = defer()
    const { s } = harness({ getBusinessSchedule: id => id === 1 ? first.promise : second.promise })
    s.form.shopId = 1; const a = s.load(); s.form.shopId = 2; const b = s.load()
    second.resolve(setting(2, '05:00')); await b; first.resolve(setting(1, '07:00')); await a
    assert.equal(s.form.shopId, 2); assert.equal(s.form.businessDayStart, '06:00'); assert.equal(s.loadedShopId.value, 2)
  })
  test(`${file}：读取失败阻止旧数据保存`, async () => {
    const { s, calls } = harness({ getBusinessSchedule: async () => { throw Error('network') } })
    s.form.shopId = 1; await s.load(); await s.submit()
    assert.equal(calls.save.length, 0); assert.ok(s.loadError.value); assert.equal(s.loading.value, false)
  })
  test(`${file}：缺失分界或相同开关门时间阻止保存`, async () => {
    const { s, calls } = harness(); s.form.shopId = 1; await s.load()
    s.form.businessDayStart = ''; await s.submit(); s.form.businessDayStart = '06:00'; s.form.closingTime = s.form.openingTime; await s.submit()
    assert.equal(calls.save.length, 0); assert.equal(calls.warnings.length, 2)
  })
  test(`${file}：读取期间和重复点击不会发起保存`, async () => {
    const pending = defer(); let count = 0
    const { s } = harness({ saveBusinessSchedule: () => { count++; return pending.promise } })
    s.form.shopId = 1; await s.submit(); assert.equal(count, 0); await s.load()
    const job = s.submit(); await s.submit(); assert.equal(count, 1); pending.resolve(); await job; assert.equal(s.saving.value, false)
  })
  test(`${file}：保存失败可重试，不能误报成功`, async () => {
    const { s, calls } = harness({ saveBusinessSchedule: async () => { throw Error('network') } })
    s.form.shopId = 1; await s.load(); await assert.rejects(s.submit())
    assert.equal(s.saving.value, false); assert.equal(calls.successes.length, 0); assert.equal(calls.codes.length, 0)
  })
  test(`${file}：卸载后不应用响应，清空门店时停止加载`, async () => {
    const pending = defer(); const { s, unmount } = harness({ getBusinessSchedule: () => pending.promise })
    s.form.shopId = 1; const job = s.load(); unmount(); pending.resolve(setting(1, '09:00')); await job
    assert.equal(s.form.businessDayStart, '06:00'); s.form.shopId = 0; await s.load(); assert.equal(s.loading.value, false)
  })
  test(`${file}：真实SFC编译，保存受权限保护，独立时间控件支持次日结束`, () => {
    assert.ok(compiler.compileScript(descriptor, { id: 'business-schedule', inlineTemplate: true }).content)
    assert.match(source, /v-model="form.businessDayStart" disabled/); assert.match(source, /次日结束/); assert.match(source, /store:shop:update/); assert.doesNotMatch(source, /v-model="hours" is-range/)
  })
}
