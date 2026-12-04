import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { createTimingObserver } from '@/utils/order-timing'
import { TabletStaffError, tabletStaffOverview } from '@/api/mall/store/tablet/staff'
import type { TabletOverview } from '@/api/mall/store/tablet'

export function useTabletSync() {
  const timing = createTimingObserver({
    client: 'tablet',
    clockUrl: () => `${import.meta.env.VITE_BASE_URL || window.location.origin}/app-api/dine-order/timing/clock`,
    render: callback => { void nextTick(() => requestAnimationFrame(() => requestAnimationFrame(() => {
      if (document.visibilityState !== 'hidden') callback('animation-frame')
    }))) },
    visible: (view, trace) => view?.tables?.some(table => table.orders?.some(order =>
      String(order.id) === String(trace.orderId) && order.items?.some(item => String(item.batchId) === String(trace.batchId))
    )) ? 'batch' : false
  })
  const token = ref('')
  const snapshot = ref<TabletOverview>()
  const connected = ref(false)
  const lastUpdated = ref(0)
  const error = ref('')
  const now = ref(Date.now())
  let socket: WebSocket | undefined
  let reconnect: ReturnType<typeof setTimeout> | undefined
  let timer: ReturnType<typeof setInterval> | undefined
  let controller: AbortController | undefined
  let generation = 0
  let running = false
  let dirty = false
  let lastFetch = 0
  let lastPing = 0
  let lastPong = 0
  let retries = 0
  let disposed = false
  let flight: Promise<void> | undefined
  let snapshotContent = ''
  let pushRevision = 0
  const seenEvents = new Set<string>()

  const remember = (eventId?: string) => {
    if (!eventId) return false
    if (seenEvents.has(eventId)) return true
    seenEvents.add(eventId)
    if (seenEvents.size > 200) seenEvents.delete(seenEvents.values().next().value!)
    return false
  }
  const applyOrderDelta = (message: any) => {
    const order = message?.order
    if (!order || !snapshot.value) return false
    const table = snapshot.value.tables.find(value => String(value.id) === String(order.tableId))
    if (!table || !order.id) return false
    const current = table.orders.findIndex(value => String(value.id) === String(order.id))
    if (current >= 0 && Number(table.orders[current].stateVersion) > Number(order.version)) return true
    const next = {
      id: order.id, tableId: order.tableId, orderState: order.orderState, dineModel: order.dineModel,
      stateVersion: order.version, timeout: !!order.isTimeout, createTime: order.createTime,
      mark: order.mark || '', gifts: [], coupons: [], vouchers: [],
      items: (order.items || []).map((item: any) => ({ ...item, orderId: order.id,
        batchState: item.batchState ?? (order.dineModel === 2 ? 20 : order.orderState),
        making: item.making || 0, ready: item.ready || 0, remark: item.remark || '' }))
    }
    if (current >= 0) table.orders.splice(current, 1, next)
    else table.orders.push(next)
    snapshot.value.generatedAt = Date.now()
    return true
  }

  const syncText = computed(() => {
    if (!token.value) return '请登录员工账号'
    if (error.value) return error.value
    return connected.value ? '实时同步中' : '连接中断，正在重试'
  })
  const logout = () => {
    timing.reset()
    generation++
    token.value = ''
    snapshot.value = undefined
    lastUpdated.value = 0
    error.value = ''
    snapshotContent = ''
    seenEvents.clear()
    dirty = false
    if (reconnect) clearTimeout(reconnect)
    reconnect = undefined
    controller?.abort()
    socket?.close()
    socket = undefined
    connected.value = false
  }

  // 全量查询串行执行；推送只标记需要刷新，防止 HTTP 与推送快照乱序覆盖。
  const refresh = (): Promise<void> => {
    if (!token.value || disposed) return Promise.resolve()
    if (running) {
      dirty = true
      return flight!
    }
    running = true
    flight = (async () => {
      do {
        dirty = false
        const current = generation
        const credential = token.value
        const revision = pushRevision
        controller = new AbortController()
        lastFetch = Date.now()
        const run = timing.begin()
        try {
          const next = await tabletStaffOverview(credential, controller.signal)
          if (current !== generation || disposed) continue
          // 请求发出后收到推送，该响应可能已过期，保留推送数据并补拉。
          if (revision !== pushRevision) { dirty = true; continue }
          // 生成时间不代表业务变化，避免兜底查询反复重建列表。
          const content = JSON.stringify({ ...next, generatedAt: 0 })
          if (content !== snapshotContent) {
            snapshotContent = content
            snapshot.value = next
          } else if (snapshot.value) snapshot.value.generatedAt = next.generatedAt
          lastUpdated.value = Date.now()
          error.value = ''
          timing.complete(run, next, () => current === generation && !disposed)
        } catch (cause) {
          if (current !== generation || disposed) continue
          if (cause instanceof TabletStaffError && (cause.code === 401 || cause.code === 403)) {
            logout()
            error.value = cause.message
          } else {
            error.value = '同步失败，保留上次数据并重试'
          }
        }
      } while (dirty && token.value && !disposed)
    })().finally(() => {
      running = false
      flight = undefined
    })
    return flight
  }

  const sendPing = () => {
    if (socket?.readyState === WebSocket.OPEN) {
      socket.send(JSON.stringify({ type: 'ping', token: token.value }))
      lastPing = Date.now()
    }
  }
  const connect = () => {
    if (!token.value || disposed || socket) return
    const url = new URL(
      import.meta.env.VITE_BASE_URL || window.location.origin,
      window.location.origin
    )
    url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:'
    url.pathname = url.pathname.replace(/\/$/, '') + '/tablet/staff/ws'
    url.search = ''
    const current = new WebSocket(url.toString())
    socket = current
    current.onopen = () => {
      if (socket !== current) return
      connected.value = true
      retries = 0
      lastPong = Date.now()
      sendPing()
      void refresh()
    }
    current.onmessage = ({ data }) => {
      if (socket !== current) return
      try {
        const message = JSON.parse(data)
        if (message.type === 'pong') lastPong = Date.now()
        if (message.type === 'tablet-order-sync') {
          timing.received(message)
          if (remember(message.eventId)) return
          pushRevision++
          if (applyOrderDelta(message)) {
            snapshotContent = ''
            lastUpdated.value = Date.now(); error.value = ''
            const run = timing.begin()
            timing.complete(run, snapshot.value, () => !disposed && socket === current)
          } else void refresh()
        }
        if (message.type === 'tablet-refresh' && !remember(message.eventId)) { pushRevision++; timing.received(message); void refresh() }
      } catch {
        /* 无法识别的消息不改变当前数据。 */
      }
    }
    current.onclose = ({ code }) => {
      if (socket !== current) return
      socket = undefined
      connected.value = false
      if (code === 1008) {
        logout()
        error.value = '员工登录已失效或权限已撤销，请重新登录'
        return
      }
      if (token.value && !disposed) {
        reconnect = setTimeout(connect, Math.min(10000, 1000 * 2 ** retries++))
      }
    }
    current.onerror = () => current.close()
  }
  const start = async (credential: string) => {
    logout()
    token.value = credential
    connect()
    await refresh()
  }
  const resume = () => {
    if (document.visibilityState === 'hidden') return
    connect()
    void refresh()
  }
  onMounted(() => {
    connect()
    void refresh()
    timer = setInterval(() => {
      now.value = Date.now()
      if (!token.value || document.visibilityState === 'hidden') return
      if (connected.value && now.value - lastPong > 35000) socket?.close()
      if (connected.value && now.value - lastPing >= 10000) sendPing()
      // 前台每两秒兜底，推送遗漏时也能补拉；慢请求期间不堆积轮询。
      if (!running && now.value - lastFetch >= 2000) void refresh()
    }, 1000)
    window.addEventListener('online', resume)
    document.addEventListener('visibilitychange', resume)
  })
  onBeforeUnmount(() => {
    disposed = true
    generation++
    controller?.abort()
    if (reconnect) clearTimeout(reconnect)
    socket?.close()
    socket = undefined
    if (timer) clearInterval(timer)
    window.removeEventListener('online', resume)
    document.removeEventListener('visibilitychange', resume)
  })
  return { token, snapshot, connected, lastUpdated, now, syncText, error, start, logout, refresh }
}
