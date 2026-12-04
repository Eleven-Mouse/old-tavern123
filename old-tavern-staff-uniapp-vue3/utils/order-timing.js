// 三端保留相同诊断实现；只记录关联编号和时间，不记录请求体、身份或凭证。
const marker = 'ORDER_TIMING '
globalThis.__orderTimingVersion = 1
const validId = value => typeof value === 'string' && /^[A-Za-z0-9-]{8,80}$/.test(value)
const monotonic = () => typeof performance !== 'undefined' && performance.now ? performance.now() : Date.now()

export function timingEnabled() {
  try {
    return globalThis.__orderTimingEnabled === true || (typeof uni !== 'undefined' && uni.getStorageSync('orderTimingEnabled') === true)
  } catch { return false }
}

export function timingRecord(stage, trace, extra = {}) {
  try {
    if (!validId(trace?.traceId)) return
    const record = { stage, traceId: trace.traceId, at: Date.now(), ...extra }
    const records = globalThis.__orderTimingRecords || (globalThis.__orderTimingRecords = [])
    records.push(record)
    if (records.length > 1000) records.splice(0, records.length - 1000)
    console.info(marker + JSON.stringify(record))
  } catch { /* 诊断失败不能改变业务结果。 */ }
}

export function beginOrderTiming(url) {
  if (!timingEnabled() || !/^\/dine-order\/v2\/(submit|guest\/submit|submit-with-benefits)$/.test(url)) return null
  const trace = { traceId: `${Date.now()}-${Math.random().toString(36).slice(2, 12)}` }
  const start = monotonic()
  timingRecord('submit_start', trace, { client: 'customer' })
  return {
    traceId: trace.traceId,
    finish(success, result) {
      timingRecord(success ? 'submit_response' : 'submit_failed', trace, {
        client: 'customer', durationMs: Math.max(0, monotonic() - start),
        ...(success && result?.batchId ? { batchId: result.batchId } : {}),
        ...(success && result?._orderTiming ? { committedAt: result._orderTiming.committedAt,
          orderId: result._orderTiming.orderId, tableId: result._orderTiming.tableId,
          replayed: result._orderTiming.replayed === true } : {})
      })
    }
  }
}

function clockProbe(url, trace, client) {
  const startedAt = Date.now(), started = monotonic()
  const finish = serverAt => {
    if (Number.isFinite(serverAt)) timingRecord('clock_sample', trace, {
      client, startedAt, serverAt, rttMs: Math.max(0, monotonic() - started)
    })
  }
  try {
    if (typeof uni !== 'undefined') {
      uni.request({ url, timeout: 5000, success: response => {
        if (response.statusCode === 200 && response.data?.code === 0) finish(response.data.data?.serverAt)
      }, fail() {} })
    } else if (typeof fetch !== 'undefined') {
      fetch(url, { cache: 'no-store', signal: AbortSignal.timeout(5000) })
        .then(response => response.ok ? response.json() : null)
        .then(body => { if (body?.code === 0) finish(body.data?.serverAt) }).catch(() => {})
    }
  } catch { /* 校时失败时报告保留跨设备耗时未知。 */ }
}

export function afterTimingRender(callback) {
  const painted = () => {
    if (typeof requestAnimationFrame === 'function') {
      requestAnimationFrame(() => requestAnimationFrame(() => callback('animation-frame')))
    } else callback('uni-nextTick')
  }
  if (typeof uni !== 'undefined' && typeof uni.nextTick === 'function') uni.nextTick(painted)
  else if (typeof requestAnimationFrame === 'function') painted()
}

export function createTimingObserver({ client, clockUrl, render, visible }) {
  const pending = new Map()
  let generation = 0
  return {
    received(message) {
      try {
        const content = typeof message.content === 'string' ? JSON.parse(message.content) : message.content
        const trace = message.timing || content?.timing
        if (!validId(trace?.traceId) || !Number.isFinite(trace.committedAt) || !trace.batchId || pending.has(trace.traceId)) return
        if (pending.size >= 50) pending.delete(pending.keys().next().value)
        const entry = { ...trace, receivedAt: Date.now(), generation }
        pending.set(trace.traceId, entry)
        timingRecord('push_received', entry, { client, orderId: trace.orderId, batchId: trace.batchId,
          tableId: trace.tableId, committedAt: trace.committedAt, sentAt: trace.sentAt })
        clockProbe(clockUrl(), entry, client)
      } catch { /* 普通业务通知不要求存在诊断字段。 */ }
    },
    begin() {
      const started = monotonic(), startedAt = Date.now()
      for (const [id, entry] of pending) if (startedAt - entry.receivedAt > 120000) pending.delete(id)
      return { entries: [...pending.values()], started, startedAt }
    },
    complete(run, view, isCurrent) {
      for (const entry of run.entries) {
        if (entry.generation !== generation || !isCurrent()) continue
        const scope = visible(view, entry)
        timingRecord('refresh_return', entry, { client, startedAt: run.startedAt,
          durationMs: Math.max(0, monotonic() - run.started), matched: !!scope })
        if (!scope) continue
        render(boundary => {
          if (entry.generation !== generation || !isCurrent() || pending.get(entry.traceId) !== entry) return
          // H5 必须核对真实可见节点；快照存在但被筛选/折叠/滚出视口时，不宣称已显示。
          if (typeof document !== 'undefined') {
            const attribute = scope === 'batch' ? 'data-order-timing-batch' : 'data-order-timing-table'
            const id = scope === 'batch' ? entry.batchId : entry.tableId
            const shown = [...document.querySelectorAll(`[${attribute}]`)].some(node => {
              if (node.getAttribute(attribute) !== String(id)) return false
              const rect = node.getBoundingClientRect()
              return rect.width > 0 && rect.height > 0 && rect.bottom > 0 && rect.right > 0
                && rect.top < window.innerHeight && rect.left < window.innerWidth
            })
            if (document.visibilityState === 'hidden' || !shown) return
          }
          timingRecord('displayed', entry, { client, scope, renderBoundary: boundary })
          pending.delete(entry.traceId)
        })
      }
    },
    reset() { generation++; pending.clear() }
  }
}
