const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const source = fs.readFileSync(path.join(__dirname, '../utils/offline-queue-core.js'), 'utf8')
const modulePromise = import(`data:text/javascript;base64,${Buffer.from(source).toString('base64')}`)
async function fixture(overrides = {}) {
  const { createOfflineQueue } = await modulePromise
  let storage = [], owner = { staffId: 1, token: 'original' }, time = 1000
  const calls = []
  const deps = { read: () => structuredClone(storage), write: data => { storage = structuredClone(data) },
    identity: () => owner, now: () => time,
    send: async data => { calls.push(data); return { status: 'DELIVERED', orderId: 'one' } },
    query: async () => ({ status: 'RESERVED' }), cancel: async () => ({ status: 'CANCELLED' }), ...overrides }
  const queue = createOfflineQueue(deps)
  const payload = { requestId: 'fixed-request-00001', staffId: 1, memberId: 8, sessionToken: 'original-table-session',
    expectedTotal: '20.00', order: { tableId: 3, productId: ['1'], number: ['1'], spec: ['杯'] } }
  return { queue, payload, calls, deps, owner: data => { owner = data }, advance: () => { time += 400000 },
    reopen: () => createOfflineQueue(deps) }
}
test('发送前完整落盘，重复flush只发一次，固定编号与会员会话不变', async () => {
  const f = await fixture(); f.queue.enqueue(f.payload, { tableCode: 'A1' })
  assert.equal(f.queue.list()[0].state, 'SAVED')
  await Promise.all([f.queue.flush(), f.queue.flush()])
  assert.equal(f.calls.length, 1); assert.deepEqual(f.calls[0], f.payload)
  assert.equal(f.queue.list()[0].state, 'DELIVERED')
})
test('响应丢失后重开应用先查原结果，不再出单', async () => {
  let sends = 0, queries = 0
  const f = await fixture({ send: async () => { sends++; throw new Error('响应丢失') }, query: async () => {
    queries++; return { status: 'DELIVERED', orderId: 'original-order' }
  } })
  f.queue.enqueue(f.payload, {}); await f.queue.flush()
  assert.equal(f.queue.list()[0].state, 'UNKNOWN'); f.advance()
  const recovered = f.reopen(); await recovered.flush()
  assert.equal(sends, 1); assert.equal(queries, 1); assert.equal(recovered.list()[0].result.orderId, 'original-order')
})
test('断网后退避，之后携带原请求编号补交', async () => {
  let attempts = 0
  const f = await fixture({ send: async data => { attempts++; if (attempts === 1) throw new Error('断网'); return { status: 'DELIVERED', orderId: data.requestId } } })
  f.queue.enqueue(f.payload, {}); await f.queue.flush(); await f.queue.flush()
  assert.equal(attempts, 1); assert.equal(f.queue.list()[0].nextAt, 3000); f.advance(); await f.queue.flush()
  assert.equal(attempts, 2); assert.equal(f.queue.list()[0].result.orderId, f.payload.requestId)
})
test('退出登录和切换员工不提交原请求', async () => {
  const f = await fixture(); f.queue.enqueue(f.payload, {})
  f.owner({ staffId: 2, token: 'another' }); await f.queue.flush(); assert.equal(f.calls.length, 0)
  assert.equal(f.queue.list().length, 0)
  f.owner({ staffId: 1, token: '' }); await f.queue.flush(); assert.equal(f.calls.length, 0)
})
test('相同编号不同会员或商品参数拒绝，持久化失败不发送', async () => {
  const f = await fixture(); f.queue.enqueue(f.payload, {})
  assert.throws(() => f.queue.enqueue({ ...f.payload, memberId: 9 }, {}), /不能修改/)
  const failed = await fixture({ write: () => { throw new Error('存储满') } })
  assert.throws(() => failed.queue.enqueue(failed.payload, {}), /存储满/); assert.equal(failed.calls.length, 0)
})
for (const reason of ['原会员已失效', '桌台会话已失效', '原加单订单已结账', '库存不足', '商品金额已变化']) {
  test(`业务失败停止自动重试：${reason}`, async () => {
    let count = 0
    const f = await fixture({ send: async () => { count++; throw Object.assign(new Error(reason), { business: true }) } })
    f.queue.enqueue(f.payload, {}); await f.queue.flush(); f.advance(); await f.queue.flush(f.payload.requestId)
    assert.equal(count, 1); assert.equal(f.queue.list()[0].state, 'BLOCKED')
  })
}
test('未知请求取消必须先由服务端确认，若已收单保留原结果', async () => {
  const f = await fixture({ send: async () => { throw new Error('响应丢失') }, cancel: async () => ({ status: 'DELIVERED', orderId: 'one' }) })
  f.queue.enqueue(f.payload, {}); await f.queue.flush(); await f.queue.cancelDraft(f.payload.requestId)
  assert.equal(f.queue.list()[0].state, 'DELIVERED'); assert.equal(f.queue.list()[0].result.orderId, 'one')
})
test('取消核实时阻止自动补交同时发送', async () => {
  let finish
  const f = await fixture({ cancel: () => new Promise(resolve => { finish = resolve }) })
  f.queue.enqueue(f.payload, {})
  const cancelling = f.queue.cancelDraft(f.payload.requestId), flushing = f.queue.flush()
  assert.equal(f.calls.length, 0)
  finish({ status: 'CANCELLED' }); await Promise.all([cancelling, flushing])
  assert.equal(f.queue.list()[0].state, 'CANCELLED'); assert.equal(f.calls.length, 0)
})
test('不完整成功响应保留未知状态，未获服务端确认不能取消', async () => {
  const f = await fixture({ send: async () => ({ status: 'DELIVERED' }), cancel: async () => ({ status: 'UNKNOWN' }) })
  f.queue.enqueue(f.payload, {}); await f.queue.flush(); assert.equal(f.queue.list()[0].state, 'UNKNOWN')
  await assert.rejects(f.queue.cancelDraft(f.payload.requestId), /未确认取消/)
  assert.equal(f.queue.list()[0].state, 'UNKNOWN')
})
