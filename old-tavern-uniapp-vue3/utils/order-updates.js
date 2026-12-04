import { VUE_APP_API_URL } from '@/config'

// 仅订阅已登录会员的通知；访客继续通过带桌台凭证的 HTTP 查询更新。
export function createOrderUpdates({ token, refresh }) {
  let active = false, online = true, socket, reconnect, timer, credential = '', retries = 0, generation = 0, connectingAt = 0
  const close = () => { const previous = socket; socket = undefined; try { previous?.close({}) } catch {} }
  const valid = task => active && socket === task && credential === token()
  const update = () => {
    const current = generation
    void Promise.resolve().then(() => { if (active && current === generation) return refresh() }).catch(() => {})
  }
  const connect = () => {
    if (!active || !online || socket || !credential || credential !== token()) return
    let task
    const retry = () => {
      if (socket !== task) return
      close()
      if (active && !reconnect) reconnect = setTimeout(() => {
        reconnect = undefined
        connect()
      }, Math.min(10000, 1000 * 2 ** Math.min(retries++, 4)))
    }
    try {
      task = uni.connectSocket({
        url: VUE_APP_API_URL.replace(/^http/, 'ws').replace(/\/app-api\/?$/, '/infra/ws') + '?token=' + encodeURIComponent(credential),
        success() {}
      })
      if (!task?.onOpen || !task?.onMessage || !task?.onClose || !task?.onError) {
        task?.close?.({})
        return
      }
      socket = task
      connectingAt = Date.now()
      task.onOpen(() => { if (valid(task)) { connectingAt = 0; retries = 0; update() } })
      task.onMessage(({ data }) => {
        if (!valid(task)) return
        try {
          const message = typeof data === 'string' ? JSON.parse(data) : data
          if (['order-sync', 'table-sync'].includes(message?.type)) update()
        } catch {}
      })
      task.onClose(retry)
      task.onError(retry)
    } catch { if (task) retry() }
  }
  const networkChanged = ({ isConnected }) => {
    if (!active) return
    online = isConnected
    clearTimeout(reconnect); reconnect = undefined
    close()
    if (isConnected) { connect(); update() }
  }
  const stop = () => {
    active = false; generation++
    clearTimeout(reconnect); reconnect = undefined
    clearInterval(timer); timer = undefined
    uni.offNetworkStatusChange?.(networkChanged)
    close()
  }
  const start = () => {
    if (active && credential === token()) return
    stop()
    active = true; online = true; credential = token() || ''; retries = 0
    uni.onNetworkStatusChange?.(networkChanged)
    connect()
    timer = setInterval(() => {
      if (credential !== (token() || '')) { start(); update() }
      if (socket && connectingAt && Date.now() - connectingAt >= 10000) close()
      if (!socket && !reconnect) connect()
    }, 1000)
  }
  return { start, stop }
}
