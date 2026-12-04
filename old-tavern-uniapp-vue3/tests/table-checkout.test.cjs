const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const root = path.join(__dirname, '..')
const utility = vm.createContext({})
vm.runInContext(fs.readFileSync(path.join(root, 'utils/table-bill.js'), 'utf8').replace('export function', 'function') + '\nglobalThis.group = groupBillItems', utility)

test('相同规格合并数量与分币金额，保留不同状态与原批次，备注或价格不同不合并', () => {
  const line = { id: 1, title: '莫吉托', spec: '标准', unitPrice: '0.10', lineAmount: '0.10', number: 1, image: 'mojito.png', remark: '' }
  const groups = utility.group([
    { orderNo: 'first', state: 50, items: [line] },
    { orderNo: 'second', state: 30, items: [{ ...line, id: 2, number: 2, lineAmount: '0.20' }] },
    { orderNo: 'third', state: 20, items: [{ ...line, remark: '少冰' }, { ...line, unitPrice: '0.20' }, { ...line, number: 0 }] }
  ])
  assert.equal(groups.length, 3)
  assert.equal(groups[0].number, 3)
  assert.equal(groups[0].lineAmount, '0.30')
  assert.equal(groups[0].progress, '已上桌 1 · 制作中 2')
  assert.equal(groups[0].batches.length, 2)
})

const stripPlatform = source => {
  const stack = [true]
  return source.split(/\r?\n/).filter(line => {
    const match = line.match(/#ifdef\s+([\w-]+)/)
    if (match) { stack.push(stack.at(-1) && match[1] === 'MP-WEIXIN'); return false }
    if (/#endif/.test(line)) { stack.pop(); return false }
    return stack.at(-1)
  }).join('\n')
}
const source = stripPlatform(fs.readFileSync(path.join(root, 'pages-checkout/table/table.vue'), 'utf8')
  .match(/<script setup>([\s\S]*?)<\/script>/)[1])
  .replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
const bill = { tableCode: 'A01', orders: [{ orderNo: 'D1' }, { orderNo: 'D2' }], unpaidAmount: '75.00' }
const fixture = (options = {}) => {
  const lifecycle = {}, calls = [], storage = {}, timers = new Map()
  let paymentResolve
  const context = vm.createContext({ ref, computed, createOrderUpdates: () => ({ start() {}, stop() {} }), DINE_ONLINE_PAYMENT_ENABLED: options.online !== false,
    useMainStore: () => ({ tableInfo: { tableId: 5, sessionToken: 'valid' } }),
    onLoad: fn => { lifecycle.load = fn }, onShow: fn => { lifecycle.show = fn },
    onHide: fn => { lifecycle.hide = fn }, onUnload: fn => { lifecycle.unload = fn },
    tableCheckoutPreview: options.preview || (async () => ({ bill, snapshot: 'frozen-versions', canSettle: true, reason: '', settlement: null })),
    tableCheckoutOnline: async req => { calls.push(req); return { settlementNo: 'TB1', status: 'ONLINE_PENDING', amount: '75.00', payType: 'weixin', tradeType: 'JSAPI', data: { timeStamp: '1', nonceStr: 'n', package: 'prepay_id=x', paySign: 's' } } },
    tableCheckoutOffline: async req => { calls.push(req); return { settlementNo: 'TB1', status: 'OFFLINE_PENDING', amount: '75.00', payType: 'offline' } },
    tableCheckoutReconcile: options.reconcile || (async () => ({ settlementNo: 'TB1', status: 'PAID', amount: '75.00', payType: 'weixin' })),
    tableCheckoutCancelOffline: async () => ({ status: 'CLOSED' }),
    tableCheckoutSwitchOffline: async () => ({ settlementNo: 'TB1', status: 'ONLINE_PENDING', message: '结果未知' }),
    setTimeout: fn => { const key = timers.size + 1; timers.set(key, fn); return key }, clearTimeout: key => timers.delete(key),
    uni: { getStorageSync: key => storage[key], setStorageSync: (key, value) => { storage[key] = value },
      showModal: options.modal || (async () => ({ confirm: true })), showToast() {}, login: async () => ({ code: 'wx-code' }),
      requestPayment: () => new Promise(resolve => { paymentResolve = resolve }), switchTab() {}, navigateTo() {} }
  })
  vm.runInContext(source + '\nglobalThis.page = { bill, settlement, canSettle, canWechat, canAlipay, error, busy, pay, refresh, requestId, reconcile, cancelOffline }', context)
  lifecycle.load()
  return { page: context.page, lifecycle, calls, storage, timers, finishPayment: () => paymentResolve() }
}
const flush = async () => { for (let i = 0; i < 12; i++) await Promise.resolve() }

test('线下首发隐藏线上方式，直接调用线上处理函数也不创建交易，线下结账保持可用', async () => {
  const f = fixture({ online: false }); f.lifecycle.show(); await flush()
  assert.equal(f.page.canWechat.value, false); assert.equal(f.page.canAlipay.value, false)
  await f.page.pay('weixin'); assert.equal(f.calls.length, 0)
  assert.match(f.page.error.value, /线下收款/)
  await f.page.pay('offline')
  assert.equal(f.calls.length, 1); assert.equal(f.calls[0].payType, 'offline')
  f.lifecycle.unload()
})

test('多批订单只发起一次整桌付款，带服务端快照，支付前保存结算单供返回后查询', async () => {
  const f = fixture(); f.lifecycle.show(); await flush()
  const first = f.page.pay('weixin'); await flush()
  await f.page.pay('weixin')
  assert.equal(f.calls.length, 1)
  assert.equal(f.calls[0].snapshot, 'frozen-versions')
  assert.equal(f.calls[0].wxCode, 'wx-code')
  assert.equal(f.storage['table-checkout-5'].settlement.settlementNo, 'TB1')
  assert.equal(f.storage['table-checkout-5'].settlement.data, undefined)
  f.finishPayment(); await first
  assert.equal(f.page.settlement.value.status, 'PAID')
  f.lifecycle.unload()
})

test('页面隐藏后迟到预览不能覆盖页面，也不继续轮询', async () => {
  let resolve
  const f = fixture({ preview: () => new Promise(done => { resolve = done }) })
  f.lifecycle.show(); f.lifecycle.hide()
  resolve({ bill, canSettle: true, snapshot: 'old' }); await flush()
  assert.equal(f.page.bill.value, null)
  assert.equal(f.timers.size, 0)
})

test('线下整桌请求一次覆盖全部订单，撤销后可重新取得快照', async () => {
  const f = fixture({ reconcile: async () => ({ settlementNo: 'TB1', status: 'OFFLINE_PENDING', amount: '75.00', payType: 'offline' }),
    preview: async () => ({ bill, snapshot: 'frozen-versions', canSettle: true, settlement: null }) })
  f.lifecycle.show(); await flush()
  await f.page.pay('offline')
  assert.equal(f.calls.length, 1)
  assert.equal(f.calls[0].payType, 'offline')
  f.page.settlement.value = { settlementNo: 'TB1', status: 'OFFLINE_PENDING' }
  await f.page.cancelOffline()
  assert.equal(f.page.requestId.value, '')
  assert.equal(f.page.canSettle.value, true)
  f.lifecycle.unload()
})

test('账单读取失败禁止支付；列表只保留预览，详情路由已注册', async () => {
  const f = fixture({ preview: async () => { throw Error('offline') } })
  f.lifecycle.show(); await flush()
  assert.equal(f.page.canSettle.value, false)
  await f.page.pay('offline'); assert.equal(f.calls.length, 0)
  const list = fs.readFileSync(path.join(root, 'pages/order/order.vue'), 'utf8')
  assert.doesNotMatch(list, /逐笔结账|v-for="item in bill\?\.orders/)
  const routes = JSON.parse(fs.readFileSync(path.join(root, 'pages.json'), 'utf8'))
  assert.ok(routes.subPackages.find(p => p.root === 'pages-checkout').pages.some(p => p.path === 'table/table'))
  f.lifecycle.unload()
})

test('确认付款弹窗期间暂停后台刷新，不替换员工待核对金额和版本', async () => {
  let confirm, reads = 0
  const f = fixture({ modal: () => new Promise(resolve => { confirm = resolve }), preview: async () => {
    reads++
    return { bill, snapshot: 'confirmed-version', canSettle: true, settlement: null }
  } })
  f.lifecycle.show(); await flush()
  const pending = f.page.pay('offline'); await flush()
  await f.page.refresh(); assert.equal(reads, 1); assert.equal(f.calls.length, 0)
  confirm({ confirm: true }); await pending
  assert.equal(f.calls.length, 1); assert.equal(f.calls[0].snapshot, 'confirmed-version')
  f.lifecycle.unload()
})

test('后台刷新串行执行，多次通知只补拉一次', async () => {
  const pending = []
  const f = fixture({ preview: () => new Promise(resolve => pending.push(resolve)) })
  f.lifecycle.show()
  const second = f.page.refresh(); const third = f.page.refresh()
  assert.equal(pending.length, 1)
  pending[0]({ bill, snapshot: 'first', canSettle: true }); await flush()
  assert.equal(pending.length, 2)
  pending[1]({ bill, snapshot: 'second', canSettle: true })
  await Promise.all([second, third]); assert.equal(pending.length, 2)
  f.lifecycle.unload()
})
