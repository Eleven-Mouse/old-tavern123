const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, reactive, computed, nextTick } = require('vue')
const { parse } = require('vue/compiler-sfc')
const ts = require('typescript')
const dayjs = require('dayjs')
const folder = path.resolve(__dirname, '../src/views/mall/member/user')
const defer = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
const tick = () => new Promise(resolve => setImmediate(resolve))
function page(file, names, overrides = {}) {
  const source = parse(fs.readFileSync(path.join(folder, file), 'utf8')).descriptor.scriptSetup.content.replace(/^import .*$/gm, '')
  const events = []
  const context = { ref, reactive, computed, nextTick, dayjs, formatDateTime: date => dayjs(date).format('YYYY-MM-DD HH:mm:ss'),
    useMessage: () => ({ success: text => events.push(text), warning: text => events.push(text) }),
    defineExpose() {}, defineEmits: () => event => events.push(event), onMounted() {}, checkPermi: () => true,
    UserApi: {}, GiftApi: {}, OperationApi: { getOperationPage: async () => ({ list: [], total: 0 }) }, ...overrides }
  const script = ts.transpileModule(source + '\nglobalThis.page = {' + names + '}', { compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS } }).outputText
  vm.runInNewContext(script, context)
  return { s: context.page, events }
}
const listPage = overrides => page('index.vue', 'queryParams,queryFormRef,getList,handleQuery,resetQuery,list,total,listError,loading', overrides)
const detailPage = overrides => page('UserDetail.vue', 'open,detail,benefitSummary,loadProfile,loadBenefits,profileError,benefitError,profileLoading,benefitLoading,activeName,loadActiveSection,getList,list,total,loading,consumptionError,invalidateRequests,benefitText', overrides)
const formPage = overrides => page('UserForm.vue', 'open,formData,formRef,submitForm,saving,loadError,dialogVisible,legacyBirthday', overrides)

test('独立查询昵称和手机号；分页、刷新保留条件，重置回第一页', async () => {
  const calls = []
  const { s } = listPage({ OperationApi: { getOperationPage: async query => { calls.push(query); return { list: [], total: 0 } } } })
  Object.assign(s.queryParams, { nickname: '小旧', phone: '138', pageNo: 3, createTime: ['2026-01-01 00:00:00', '2026-10-24 23:59:59'] })
  await s.getList()
  assert.equal(calls[0].nickname, '小旧'); assert.equal(calls[0].phone, '138'); assert.equal(calls[0].pageNo, 3)
  s.handleQuery(); await tick(); assert.equal(calls[1].pageNo, 1)
  s.queryFormRef.value = { resetFields() { Object.assign(s.queryParams, { nickname: undefined, phone: undefined, createTime: undefined }) } }
  s.resetQuery(); await tick(); assert.equal(calls[2].nickname, undefined); assert.equal(calls[2].pageNo, 1)
})
test('快速查询只接受最后一次结果，旧请求结束不会提前关闭加载', async () => {
  const a = defer(), b = defer(); let count = 0
  const { s } = listPage({ OperationApi: { getOperationPage: () => ++count === 1 ? a.promise : b.promise } })
  const first = s.getList(), second = s.getList()
  a.resolve({ list: [{ id: 1 }], total: 1 }); await first; assert.equal(s.loading.value, true); assert.equal(s.list.value.length, 0)
  b.resolve({ list: [{ id: 2 }], total: 8 }); await second; assert.equal(s.list.value[0].id, 2); assert.equal(s.total.value, 8)
})
test('列表失败清除旧记录，重试可恢复', async () => {
  let fail = true
  const { s } = listPage({ OperationApi: { getOperationPage: async () => { if (fail) throw Error(); return { list: [], total: 0 } } } })
  s.list.value = [{ id: 7 }]; await s.getList(); assert.equal(s.listError.value, true); assert.equal(s.list.value.length, 0)
  fail = false; await s.getList(); assert.equal(s.listError.value, false)
})
test('翻页和编辑刷新期间保留总数，避免分页组件因总数归零跳回首页', async () => {
  const pending = defer()
  const { s } = listPage({ OperationApi: { getOperationPage: () => pending.promise } })
  s.total.value = 21; s.queryParams.pageNo = 2
  const loading = s.getList()
  assert.equal(s.total.value, 21); assert.equal(s.queryParams.pageNo, 2)
  pending.resolve({ list: [{ id: 1 }], total: 21 }); await loading
  assert.equal(s.queryParams.pageNo, 2)
})
test('详情快速切换隔离资料、权益与消费记录，旧请求不能覆盖新会员', async () => {
  const profiles = [defer(), defer()], summaries = [defer(), defer()], records = [defer(), defer()]; let p = 0, b = 0, r = 0
  const { s } = detailPage({ UserApi: { getUser: () => profiles[p++].promise }, GiftApi: { getMemberBenefitSummary: () => summaries[b++].promise, getMemberConsumptionPage: () => records[r++].promise } })
  s.open('userDetail', 1); s.activeName.value = 'consumption'; s.loadActiveSection()
  s.open('userDetail', 2); s.activeName.value = 'consumption'; s.loadActiveSection()
  profiles[0].resolve({ id: 1 }); summaries[0].resolve({ memberId: 1 }); records[0].resolve({ list: [{ order: { orderId: 1 } }], total: 1 }); await tick()
  assert.equal(s.detail.value.id, undefined); assert.equal(s.benefitSummary.value, undefined); assert.equal(s.list.value.length, 0); assert.equal(s.loading.value, true)
  profiles[1].resolve({ id: 2 }); summaries[1].resolve({ memberId: 2 }); records[1].resolve({ list: [{ order: { orderId: 2 } }], total: 1 }); await tick()
  assert.equal(s.detail.value.id, 2); assert.equal(s.benefitSummary.value.memberId, 2); assert.equal(s.list.value[0].order.orderId, 2)
})
test('权益失败不阻塞基础资料，分区重试恢复；消费记录按需读取', async () => {
  let fail = true, records = 0
  const { s } = detailPage({ UserApi: { getUser: async () => ({ id: 4 }) }, GiftApi: { getMemberBenefitSummary: async () => { if (fail) throw Error(); return { memberId: 4 } }, getMemberConsumptionPage: async () => { records++; return { list: [], total: 0 } } } })
  s.open('userDetail', 4); await tick(); assert.equal(s.detail.value.id, 4); assert.equal(s.benefitError.value, true); assert.equal(records, 0)
  fail = false; await s.loadBenefits(); assert.equal(s.benefitError.value, false)
  s.activeName.value = 'consumption'; s.loadActiveSection(); await tick(); s.loadActiveSection(); assert.equal(records, 1)
})
test('无权益权限时不调用汇总与消费接口', async () => {
  const { s } = detailPage({ checkPermi: () => false, UserApi: { getUser: async () => ({ id: 1 }) } })
  s.open('userDetail', 1); s.activeName.value = 'consumption'; s.loadActiveSection(); await s.getList(); await tick()
  assert.equal(s.benefitSummary.value, undefined); assert.equal(s.loading.value, false); assert.equal(s.benefitError.value, false)
})
test('资料编辑保留生日与佣金精度，等级和积分只允许专用操作写入', async () => {
  let payload
  const original = { id: 1, nickname: '会员', mobile: '13800000000', birthday: '1992-06-12', levelId: 9, integral: '1.2345', brokeragePrice: '7.9876', avatar: 'avatar-url', status: 1, spreadUid: 73 }
  const { s } = formPage({ UserApi: { getUser: async () => original, updateUser: async data => { payload = data } } })
  s.formRef.value = { clearValidate() {}, validate: async () => true }
  await s.open('update', 1); s.formData.value.nickname = '新昵称'; await s.submitForm()
  assert.equal(payload.levelId, undefined); assert.equal(payload.spreadUid, 73); assert.equal(payload.birthday, '1992-06-12'); assert.equal(payload.brokeragePrice, '7.9876'); assert.equal(payload.integral, undefined); assert.equal('mark' in payload, false)
})
test('保存防重复提交；失败后保留输入，允许重试', async () => {
  const pending = defer(); let calls = 0
  const { s } = formPage({ UserApi: { createUser: () => { calls++; return pending.promise } } })
  s.formRef.value = { clearValidate() {}, validate: async () => true }; await s.open('create'); s.formData.value.nickname = '保留输入'
  const first = s.submitForm(); await tick(); await s.submitForm(); assert.equal(calls, 1)
  pending.reject(Error()); await first; assert.equal(s.formData.value.nickname, '保留输入'); assert.equal(s.saving.value, false); assert.equal(s.dialogVisible.value, true)
})
test('编辑读取失败阻止保存；不标准的历史生日不被自动清空', async () => {
  let fail = true, writes = 0
  const { s } = formPage({ UserApi: { getUser: async () => { if (fail) throw Error(); return { id: 1, birthday: '06-12' } }, updateUser: async () => writes++ } })
  s.formRef.value = { clearValidate() {}, validate: async () => true }
  await s.open('update', 1); await s.submitForm(); assert.equal(s.loadError.value, true); assert.equal(writes, 0)
  fail = false; await s.open('update', 1); assert.equal(s.legacyBirthday.value, true); assert.equal(s.formData.value.birthday, '06-12')
})
test('消费权益沿用历史金额口径，促销流水不重复添加快照', () => {
  const { s } = detailPage()
  const row = { order: { discountAmount: 2, couponAmount: 3, voucherAmount: 0, promotionAmount: 5 }, benefits: [{ type: 5, value: '¥5' }, { type: 2, value: '1杯' }] }
  const text = s.benefitText(row)
  assert.equal((text.match(/促销抵扣/g) || []).length, 1); assert.match(text, /赠饮 1杯/); assert.match(text, /订单优惠 ¥2.00/); assert.match(text, /会员券 ¥3.00/)
})
