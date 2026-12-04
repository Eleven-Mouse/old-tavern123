const test = require('node:test'), assert = require('node:assert/strict')
const fs = require('node:fs'), vm = require('node:vm'), path = require('node:path')
const { report } = require('./report.cjs')
const { allowedSubmission, sessionAllowed } = require('./run-test-system.cjs')
const root = path.resolve(__dirname, '../..')
const source = fs.readFileSync(path.join(root, 'yshop-drink-uniapp-vue3/utils/order-timing.js'), 'utf8')
function harness() {
  let now = 10000, mono = 0
  const context = { Date: { now: () => now }, performance: { now: () => mono }, Math,
    console: { info() {} }, uni: { getStorageSync: () => false, request() {} } }
  vm.createContext(context)
  vm.runInContext(source.replace(/export /g, '') + '\nglobalThis.api={beginOrderTiming,createTimingObserver,afterTimingRender}', context)
  return { context, api: context.api, records: () => context.__orderTimingRecords || [],
    advance: ms => { now += ms; mono += ms } }
}
const trace = { traceId: 'sample-12345678', committedAt: 9000, sentAt: 9010, orderId: 2, tableId: 3, batchId: 4 }

test('三端诊断实现一致，默认关闭；采样不改变幂等请求，重试产生独立追踪号', () => {
  for (const file of ['yshop-drink-staff-uniapp-vue3/utils/order-timing.js', 'yshop-drink-vue3/src/utils/order-timing.js'])
    assert.equal(fs.readFileSync(path.join(root, file), 'utf8'), source)
  const h = harness(), url = '/dine-order/v2/guest/submit'
  assert.equal(h.api.beginOrderTiming(url), null)
  h.context.__orderTimingEnabled = true
  assert.equal(h.api.beginOrderTiming('/dine-order/checkout/online'), null)
  const first = h.api.beginOrderTiming(url), second = h.api.beginOrderTiming(url)
  assert.notEqual(first.traceId, second.traceId)
  h.advance(50); first.finish(true, { batchId: 4, _orderTiming: trace })
  assert.equal(h.records().at(-1).durationMs, 50)
  assert.equal(h.records().at(-1).committedAt, 9000)
  assert.ok(!JSON.stringify(h.records()).includes('tableSessionToken'))
})

test('请求执行中到达的新通知不归入旧响应，只有新快照真正含批次才记录显示', () => {
  const h = harness(), renders = []
  const observer = h.api.createTimingObserver({ client: 'staff', clockUrl: () => 'https://test/clock',
    render: callback => renders.push(callback), visible: (view, trace) => view?.includes(trace.batchId) ? 'batch' : false })
  const old = observer.begin()
  observer.received({ content: JSON.stringify({ timing: trace }) })
  observer.complete(old, [4], () => true)
  assert.equal(renders.length, 0)
  const fresh = observer.begin(); h.advance(200)
  observer.complete(fresh, [], () => true)
  assert.equal(renders.length, 0)
  observer.complete(fresh, [4], () => true)
  assert.equal(h.records().filter(row => row.stage === 'displayed').length, 0)
  renders[0]('test-frame')
  assert.equal(h.records().at(-1).stage, 'displayed')
  assert.equal(h.records().at(-1).scope, 'batch')
})

test('退出后迟到的渲染回调不记录旧身份已显示，坏通知不影响刷新', () => {
  const h = harness(), renders = []
  const observer = h.api.createTimingObserver({ client: 'tablet', clockUrl: () => '',
    render: callback => renders.push(callback), visible: () => 'batch' })
  observer.received({ timing: trace }); observer.complete(observer.begin(), {}, () => true)
  observer.reset(); renders[0]('test-frame')
  observer.received({ timing: { traceId: '\nprivate' } })
  assert.equal(h.records().filter(row => row.stage === 'displayed').length, 0)
})

test('报告校正时钟、保留误差及缺失阶段，不把桌台状态冒充批次显示', () => {
  const rows = [
    { stage: 'submit_start', traceId: trace.traceId, at: 10000 },
    { stage: 'submit_response', traceId: trace.traceId, at: 11000, durationMs: 1000, committedAt: 9500 },
    { stage: 'push_received', traceId: trace.traceId, client: 'staff', at: 10600 },
    { stage: 'clock_sample', traceId: trace.traceId, client: 'staff', startedAt: 11000, serverAt: 10050, rttMs: 100 },
    { stage: 'refresh_return', traceId: trace.traceId, client: 'staff', at: 10800, matched: true, durationMs: 200 },
    { stage: 'displayed', traceId: trace.traceId, client: 'staff', at: 10840, scope: 'table-status' }
  ]
  const result = report(rows), staff = result.attempts[0].clients.staff
  assert.equal(staff.commitToDisplayMs, 340)
  assert.equal(staff.clockUncertaintyMs, 50)
  assert.equal(result.clients.staff.batchDisplay.count, 0)
  assert.equal(result.clients.staff.tableStatusDisplay.count, 1)
  assert.equal(result.attempts[0].clients.tablet.commitToDisplayMs, null)
  assert.ok(result.attempts[0].clients.tablet.missing.includes('push_received'))
  rows[5].scope = 'batch'; rows[5].upperBound = true; rows[5].at = 13000
  const bounded = report(rows)
  assert.equal(bounded.clients.staff.batchDisplay.count, 0)
  assert.equal(bounded.clients.staff.batchDisplayUpperBounds.count, 1)
  assert.equal(bounded.attempts[0].clients.staff.withinOneSecond, null)
})

test('自动采样仅允许指定桌台、单份指定商品和限量请求，不使用会员权益或券', () => {
  const config = { tableId: '3', productId: '8', count: 3 }
  const data = { tableId: 3, productId: ['8'], number: ['1'], useGift: false }
  assert.equal(allowedSubmission(data, config, 0, trace.traceId), true)
  for (const patch of [{ tableId: 4 }, { productId: ['9'] }, { productId: ['8', '9'] },
    { number: ['2'] }, { useGift: true }, { couponId: '1' }])
    assert.equal(allowedSubmission({ ...data, ...patch }, config, 0, trace.traceId), false)
  assert.equal(allowedSubmission(data, config, 3, trace.traceId), false)
  assert.equal(allowedSubmission(data, config, 0, undefined), false)
})

test('复用登录态仍核验真实账号与权限，服务员令牌不能被标记成 admin', () => {
  const profile = { code: 0, data: { id: 128, username: 'cszd' } }
  const permissions = { code: 0, data: { production: true, viewAll: true } }
  assert.equal(sessionAllowed(profile, permissions, 'CSZD', 'staff'), true)
  assert.equal(sessionAllowed(profile, permissions, 'cszd', 'tablet'), true)
  assert.equal(sessionAllowed(profile, permissions, 'admin', 'tablet'), false)
  assert.equal(sessionAllowed({ code: 401 }, permissions, 'cszd', 'staff'), false)
  assert.equal(sessionAllowed(profile, { code: 403 }, 'cszd', 'staff'), false)
  assert.equal(sessionAllowed(profile, { code: 0, data: { production: false, viewAll: true } }, 'cszd', 'tablet'), false)
})

test('H5 没有 uni.nextTick 时仍等待两个浏览器帧再确认显示', () => {
  const h = harness(), frames = [], boundaries = []
  h.context.requestAnimationFrame = callback => frames.push(callback)
  h.api.afterTimingRender(boundary => boundaries.push(boundary))
  assert.equal(boundaries.length, 0)
  frames.shift()()
  assert.equal(boundaries.length, 0)
  frames.shift()()
  assert.deepEqual(boundaries, ['animation-frame'])
})
