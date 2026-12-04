// WebSocket只负责催促刷新，页面数据始终以服务端快照为准。
import { handleSessionExpired } from './session'
import { createTimingObserver, afterTimingRender } from './order-timing'

export function createStaffSync({ url, load, onState, onMessage = () => {}, onIdentityChange = () => {} }) {
  const timing = createTimingObserver({
    client: 'staff', clockUrl: () => url().replace(/^ws/, 'http').replace(/\/staff\/ws$/, '/app-api/dine-order/timing/clock'),
    render: afterTimingRender,
    visible: (view, trace) => view?.batchIds?.some(id => String(id) === String(trace.batchId)) ? 'batch'
      : view?.tables?.some(table => String(table.tableId) === String(trace.tableId)
        && String(table.currentOrderId) === String(trace.orderId)) ? 'table-status' : false
  })
  let active = false, online = true, generation = 0, credential = ''
  let socket, reconnect, timer, flight
  let dirty = false, retries = 0, connectedAt = 0, lastPong = 0, lastPing = 0, lastFetch = 0
  const state = { connected: false, syncing: false, stale: true, lastUpdated: 0, error: '' }
  const token = () => uni.getStorageSync('staffAccessToken') || ''
  const emit = patch => { Object.assign(state, patch); onState({ ...state }) }
  const current = epoch => active && online && generation === epoch && credential === token()
  const closeSocket = () => { const old = socket; socket = undefined; try { old?.close({}) } catch {} }
  const refresh = () => {
    if (!active || !online || !credential || credential !== token()) return Promise.resolve()
    dirty = true
    if (flight) return flight
    const epoch = generation
    const run = async () => {
      emit({ syncing: true })
      try {
        while (dirty && current(epoch)) {
          dirty = false; lastFetch = Date.now()
          const run = timing.begin()
          try {
            const view = await load({ isCurrent: () => current(epoch) })
            timing.complete(run, view, () => current(epoch))
            if (current(epoch)) emit({ stale: false, lastUpdated: Date.now(), error: '' })
          } catch {
            if (current(epoch)) emit({ stale: true, error: '同步失败，保留上次数据，请重试' })
          }
        }
      } finally {
        if (generation === epoch) { flight = undefined; emit({ syncing: false }) }
      }
    }
    flight = run()
    return flight
  }
  const disconnect = task => {
    if (task && task !== socket) return
    closeSocket(); emit({ connected: false })
    if (active && online && !reconnect) {
      reconnect = setTimeout(() => { reconnect = undefined; connect() }, Math.min(15000, 1000 * 2 ** Math.min(retries++, 4)))
    }
  }
  const connect = () => {
    if (!active || !online || socket || credential !== token()) return
    const epoch = generation
    let task
    let failed = false
    try {
      task = uni.connectSocket({ url: url(), success() {}, fail: () => { failed = true; if (task) disconnect(task) } })
      if (failed) { task?.close?.({}); disconnect(); return }
      if (!task?.onOpen || !task?.onMessage || !task?.onClose || !task?.onError) {
        task?.close?.({}); disconnect(); return
      }
      socket = task; connectedAt = Date.now()
      const valid = () => current(epoch) && socket === task
      task.onOpen(() => {
        if (!valid()) return
        lastPing = Date.now()
        try { task.send({ data: JSON.stringify({ type: 'ping', token: credential }), fail: () => disconnect(task) }) }
        catch { disconnect(task) }
      })
      task.onMessage(({ data }) => {
        if (!valid()) return
        if (data === 'pong') {
          lastPong = Date.now(); retries = 0
          if (!state.connected) { emit({ connected: true }); void refresh() }
          return
        }
        if (!state.connected) return
        try {
          const message = typeof data === 'string' ? JSON.parse(data) : data
          if (!['order-sync', 'table-sync', 'operation-alert', 'gift-expire', 'coupon-expire'].includes(message?.type)) return
          timing.received(message)
          // 页面确认已合并本次增量时不再拉整份桌台快照；未知消息仍走原有兜底。
          if (onMessage(message) !== true) void refresh()
        } catch {}
      })
      task.onClose(event => {
        if (socket !== task) return
        if (event?.code === 1008) {
          stop(); onIdentityChange(); emit({ error: '登录已失效或权限已撤销，请重新登录' })
          handleSessionExpired('登录已失效或权限已撤销，请重新登录')
        } else disconnect(task)
      })
      task.onError(() => { if (socket === task) disconnect(task) })
    } catch { disconnect(task) }
  }
  const networkChanged = ({ isConnected }) => {
    if (!active || online === isConnected) return
    online = isConnected; generation++; flight = undefined; dirty = false
    clearTimeout(reconnect); reconnect = undefined; closeSocket()
    emit({ connected: false, syncing: false, stale: true, error: online ? '' : '网络已断开，恢复后自动补拉' })
    if (online) { connect(); void refresh() }
  }
  const stop = () => {
    timing.reset()
    active = false; generation++; dirty = false; flight = undefined
    clearTimeout(reconnect); reconnect = undefined; clearInterval(timer); timer = undefined
    uni.offNetworkStatusChange?.(networkChanged)
    closeSocket(); emit({ connected: false, syncing: false, stale: true })
  }
  const start = () => {
    if (active && credential === token()) return
    if (credential && credential !== token()) { stop(); onIdentityChange() }
    credential = token()
    if (!credential) { emit({ stale: true, error: '登录已失效，请重新登录' }); return }
    active = true; online = true; generation++
    emit({ error: '', stale: true })
    uni.onNetworkStatusChange?.(networkChanged)
    connect(); void refresh()
    timer = setInterval(() => {
      if (credential !== token()) { stop(); onIdentityChange(); emit({ error: '登录已变化，请重新进入工作台' }); return }
      if (!online) return
      const now = Date.now()
      if (state.lastUpdated && now - state.lastUpdated > 30000 && !state.stale) {
        emit({ stale: true, error: '数据暂未更新，请刷新后再操作' })
      }
      if (state.connected && now - lastPong > 30000) disconnect(socket)
      else if (state.connected && now - lastPing >= 10000) {
        lastPing = now
        const task = socket
        try { task?.send({ data: JSON.stringify({ type: 'ping', token: credential }), fail: () => disconnect(task) }) } catch { disconnect(task) }
      } else if (socket && !state.connected && now - connectedAt > 10000) disconnect(socket)
      // 推送中断时加快补拉，慢请求期间不额外排入轮询。
      if (!flight && now - lastFetch >= (state.connected ? 15000 : 2000)) void refresh()
    }, 1000)
  }
  return { start, stop, refresh }
}
