const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm')
const { ref, reactive, computed, nextTick } = require('vue')
const { parse } = require('vue/compiler-sfc')
const ts = require('typescript')
const dayjs = require('dayjs')
const folder = path.resolve(__dirname, '../src/views/mall/member')
const defer = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
const tick = () => new Promise(resolve => setImmediate(resolve))
function page(name, names, overrides = {}) {
  const source = parse(fs.readFileSync(path.join(folder, name, 'index.vue'), 'utf8')).descriptor.scriptSetup.content.replace(/^import[\s\S]*?from ['"][^'"]+['"]\r?$/gm, '')
  const events = []
  let requestSequence = 0
  const context = { ref, reactive, computed, nextTick, onMounted() {}, Date, dayjs, crypto: require('node:crypto').webcrypto,
    generateUUID: () => `grant-request-${++requestSequence}`,
    useMessage: () => ({ success: value => events.push(value), error: value => events.push(value) }),
    Api: {}, GiftApi: {}, ProductApi: {}, DineOrderApi: {}, ...overrides }
  const script = ts.transpileModule(source + '\nglobalThis.page = {' + names + '}', { compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS } }).outputText
  vm.runInNewContext(script, context)
  return { s: context.page, events }
}
const level = overrides => page('level', 'open,form,formRef,visible,save,saving,load,list,error,loading,keyword,appliedKeyword,filteredList,applyFilter,reset', overrides)
const benefit = overrides => page('benefit', 'open,form,formRef,visible,save,saving,getList,list,filters,search,reset,filteredList,loadProducts,products,productsError', overrides)
const gift = overrides => page('gift', 'open,formData,formRef,submit,visible,saving,rules,queryParams,getList,search,reset,total,list,error,logQuery,getLogs,logs,logTotal,logLoading,logError', overrides)
const reminder = overrides => page('expire-reminder', 'kind,days,getList,list,loading,error,loadConfig,noticeConfig,configError,loadLogs,logs,logQuery,logTotal', overrides)
const consumption = overrides => page('consume-record', 'query,range,getList,search,reset,list,total,error,loading', overrides)
const validForm = () => ({ clearValidate() {}, validate: async () => true })

test('等级弹窗编辑保留未展示图标，新增时清理旧ID与旧图标', async () => {
  const { s } = level(); s.formRef.value = validForm()
  await s.open({ id: 3, level: 2, name: '常客', discount: 0.95, icon: '/icon.png', upgradeCondition: '1000.50' })
  assert.equal(s.form.icon, '/icon.png'); assert.equal(s.form.upgradeCondition, '1000.50')
  await s.open(); assert.equal(s.form.id, undefined); assert.equal(s.form.icon, undefined); assert.equal(s.form.name, '')
})
test('等级搜索针对全量已加载数据，查询生效前不改变结果；重置恢复', () => {
  const { s } = level(); s.list.value = [{level:1,name:'新客'},{level:2,name:'常客'}]
  s.keyword.value = '常'; assert.equal(s.filteredList.value.length, 2); s.applyFilter(); assert.equal(s.filteredList.value[0].level, 2)
  s.reset(); assert.equal(s.filteredList.value.length, 2)
})
test('等级刷新竞态忽略旧响应；保存防重、失败保留输入及原金额字符串', async () => {
  const a = defer(), b = defer(), write = defer(); let reads = 0, writes = 0, payload
  const { s } = level({Api:{getLevelList:()=>++reads === 1 ? a.promise:b.promise,saveLevel:data=>{writes++;payload=data;return write.promise}}})
  const first=s.load(),second=s.load(); b.resolve([{name:'新等级'}]);await second;a.resolve([{name:'旧等级'}]);await first;assert.equal(s.list.value[0].name,'新等级')
  s.formRef.value=validForm();await s.open({id:3,name:'保留',upgradeCondition:'1000.50'});const save=s.save();await tick();await s.save();assert.equal(writes,1);assert.equal(payload.upgradeCondition,'1000.50')
  write.reject(Error());await save;assert.equal(s.form.name,'保留');assert.equal(s.visible.value,true);assert.equal(s.saving.value,false)
})
test('权益本地过滤正确处理停用状态0，重置清除条件', () => {
  const {s}=benefit();s.list.value=[{name:'折扣',status:1,benefitType:1},{name:'生日礼',status:0,benefitType:3}]
  s.filters.status=0;s.search();assert.equal(s.filteredList.value.length,1);assert.equal(s.filteredList.value[0].name,'生日礼');s.reset();assert.equal(s.filteredList.value.length,2)
})
test('赠饮商品加载上下架商品和所有分页，历史商品可回显，失败可重试', async () => {
  let fail = false
  const calls = []
  const {s} = benefit({ProductApi:{getStoreProductPage:async q=>{
    calls.push(`${q.isShow}-${q.pageNo}`)
    if (fail) throw Error('读取失败')
    if (q.isShow === '1' && q.pageNo === 1) return {list:[{id:1,storeName:'啤酒'}],total:2}
    if (q.isShow === '1') return {list:[{id:2,storeName:'鸡尾酒'}],total:2}
    return {list:[{id:3,storeName:'下架酒水'}],total:1}
  }, getStoreProduct:async id=>({id,storeName:'历史商品'})}})
  s.form.drinkProductId = 9
  await s.loadProducts()
  assert.deepEqual(calls, ['1-1','1-2','0-1'])
  assert.deepEqual(Array.from(s.products.value, p=>p.storeName), ['啤酒','鸡尾酒','下架酒水','历史商品'])
  fail = true; await s.loadProducts(); assert.equal(s.productsError.value,true); assert.equal(s.products.value.length,0)
  fail = false; await s.loadProducts(); assert.equal(s.productsError.value,false); assert.equal(s.products.value.length,4)
})
test('赠饮先核对商品，商品不存在不写入；失败后输入保留', async () => {
  let writes=0
  const {s}=benefit({ProductApi:{getStoreProduct:async()=>null},GiftApi:{saveDrinkBenefitConfig:async()=>writes++}})
  s.formRef.value=validForm();await s.open({id:1,name:'赠饮',benefitType:2,content:'规则',drinkProductId:9,status:1,sort:0});await s.save()
  assert.equal(writes,0);assert.equal(s.visible.value,true);assert.equal(s.form.drinkProductId,9);assert.equal(s.saving.value,false)
})
test('生日礼保存使用普通权益接口，保留额度有效期与停用状态，校验期间防重', async () => {
  const pending=defer();let writes=0,payload
  const {s}=benefit({GiftApi:{saveBenefitConfig:data=>{payload=data;writes++;return pending.promise},getBenefitConfigs:async()=>[]}})
  s.formRef.value=validForm();await s.open({id:5,benefitType:3,name:'生日礼',content:'礼遇',birthdayGiftAmount:20.5,birthdayValidDays:7,status:0,sort:2})
  const first=s.save();await tick();await s.save();assert.equal(writes,1);assert.equal(payload.birthdayValidDays,7);assert.equal(payload.status,0);pending.resolve();await first;assert.equal(s.visible.value,false)
})
test('赠送登记按未来到期规则校验，过期时间不可通过', () => {
  const {s}=gift();const rule=s.rules.expireTime[1];let error
  rule.validator({},'2000-01-01 00:00:00',value=>error=value);assert.ok(error)
  rule.validator({},'2099-01-01 00:00:00',value=>error=value);assert.equal(error,undefined)
})
test('赠送登记防重复提交，失败保留输入与来源，不自动改写分页条件', async () => {
  const pending=defer();let writes=0
  const {s}=gift({GiftApi:{createGift:()=>{writes++;return pending.promise}}})
  s.formRef.value=validForm();await s.open();Object.assign(s.formData,{memberId:5,source:2,amount:12.5,reason:'服务补偿',expireTime:'2099-01-01 00:00:00'});s.queryParams.pageNo=3
  const first=s.submit();await tick();await s.submit();assert.equal(writes,1);pending.reject(Error());await first
  assert.equal(s.formData.reason,'服务补偿');assert.equal(s.formData.source,2);assert.equal(s.queryParams.pageNo,3);assert.equal(s.visible.value,true)
})
test('促销权益查询保留状态0、整日范围与分页总数，旧请求不覆盖新请求', async () => {
  const a=defer(),b=defer();let count=0;const calls=[]
  const {s}=gift({GiftApi:{getGiftPage:q=>{calls.push(q);return ++count===1?a.promise:b.promise}}})
  Object.assign(s.queryParams,{pageNo:2,status:0,memberId:8,expireTime:['2026-10-01 00:00:00','2026-10-24 23:59:59']});s.total.value=30
  const first=s.getList(),second=s.getList();assert.equal(s.total.value,30);assert.equal(calls[0].status,0);assert.equal(calls[0].expireTime[1],'2026-10-24 23:59:59')
  b.resolve({list:[{id:2}],total:30});await second;a.resolve({list:[{id:1}],total:30});await first;assert.equal(s.list.value[0].id,2)
})
test('权益流水查询快照隔离与失败重试，不显示旧流水', async () => {
  let fail=true;const calls=[]
  const {s}=gift({GiftApi:{getBenefitLogPage:async q=>{calls.push(q);if(fail)throw Error();return {list:[{memberId:q.memberId}],total:21}}}})
  s.logQuery.memberId=3;s.logQuery.pageNo=2;await s.getLogs();assert.equal(s.logError.value,true);assert.equal(s.logs.value.length,0)
  fail=false;await s.getLogs();assert.equal(s.logError.value,false);assert.equal(s.logs.value[0].memberId,3);assert.equal(calls[1].pageNo,2)
})
test('到期提醒快速切换券和日期，旧响应与旧加载结束均不覆盖新范围', async () => {
  const a=defer(),b=defer();let couponDays
  const {s}=reminder({GiftApi:{getGiftExpiryReminders:()=>a.promise,getCouponExpiryReminders:d=>{couponDays=d;return b.promise}}})
  const first=s.getList();s.kind.value='COUPON';s.days.value=0;const second=s.getList();a.resolve([{id:1}]);await first;assert.equal(s.loading.value,true);assert.equal(s.list.value.length,0)
  b.resolve([{id:2}]);await second;assert.equal(couponDays,0);assert.equal(s.list.value[0].id,2)
})
test('通知渠道读取失败保持未知，重试恢复；通知记录保留分页并展示失败', async () => {
  let fail=true
  const {s}=reminder({GiftApi:{getExpiryNoticeConfig:async()=>{if(fail)throw Error();return {smsEnabled:true,wechatEnabled:false}},getExpiryNoticeLog:async q=>({list:[{status:2}],total:30})}})
  await s.loadConfig();assert.equal(s.configError.value,true);assert.equal(s.noticeConfig.value,undefined)
  fail=false;await s.loadConfig();assert.equal(s.noticeConfig.value.smsEnabled,true);s.logQuery.pageNo=2;await s.loadLogs();assert.equal(s.logQuery.pageNo,2);assert.equal(s.logs.value[0].status,2)
})
test('消费查询保留原金额与全部订单状态，传递会员和整日日期范围并正确重置', async () => {
  const calls=[]
  const {s}=consumption({DineOrderApi:{page:async q=>{calls.push(q);return {list:[{orderState:30,payableAmount:10,giftAmount:2,totalNum:3}],total:21}}}})
  s.query.memberId=7;s.query.pageNo=2;s.total.value=21;s.range.value=['2026-10-01 00:00:00','2026-10-24 23:59:59'];await s.getList()
  assert.equal(calls[0].memberId,7);assert.equal(calls[0].endTime,'2026-10-24 23:59:59');assert.equal(calls[0].orderState,undefined);assert.equal(s.list.value[0].payableAmount,10);assert.equal(s.query.pageNo,2)
  s.reset();await tick();assert.equal(calls[1].memberId,undefined);assert.equal(calls[1].startTime,undefined);assert.equal(calls[1].pageNo,1)
})

test('赠送登记按既有JSON日期解析规则发送毫秒时间戳，表单保留原日期', async () => {
  let payload
  const {s}=gift({GiftApi:{createGift:async data=>{payload=JSON.parse(JSON.stringify(data))},getGiftPage:async()=>({list:[],total:0})}})
  s.formRef.value=validForm();await s.open();Object.assign(s.formData,{memberId:11,source:1,amount:20,expireTime:'2026-10-28 00:00:00',reason:'cs'})
  await s.submit()
  assert.match(payload.expireTime,/^\d{13}$/)
  assert.equal(Number(payload.expireTime),require('dayjs')('2026-10-28 00:00:00').valueOf())
  assert.equal(s.formData.expireTime,'2026-10-28 00:00:00')
  assert.equal(payload.amount,20);assert.equal(payload.memberId,11)
})


test('赠送登记响应丢失重试沿用请求编号，重新打开弹窗才生成新编号', async () => {
  const payloads = []
  const { s } = gift({ GiftApi: { createGift: async data => { payloads.push(data); throw new Error('lost response') } } })
  s.formRef.value = validForm()
  await s.open()
  Object.assign(s.formData, { memberId: 7, source: 2, amount: 12.34, expireTime: '2099-01-01 12:00:00', reason: '老板赠送' })
  await s.submit(); await s.submit()
  assert.equal(payloads.length, 2)
  assert.equal(payloads[0].requestId, payloads[1].requestId)
  assert.ok(payloads[0].requestId)
  await s.open()
  assert.notEqual(s.formData.requestId, payloads[0].requestId)
})
