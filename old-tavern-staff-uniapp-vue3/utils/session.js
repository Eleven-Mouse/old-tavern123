// 会话失效统一出口：HTTP 401 与 WebSocket 1008 共用。
// 并发失效只触发一次跳转，避免多个请求同时 401 造成 reLaunch 风暴（APP 端会闪退）。
const LOGIN_PAGE = '/pages/login/index'
let redirecting = false

const onLoginPage = () => {
  if (typeof getCurrentPages !== 'function') return false
  const pages = getCurrentPages()
  return pages[pages.length - 1]?.route === 'pages/login/index'
}

export function handleSessionExpired(message = '登录已失效，请重新登录') {
  uni.removeStorageSync('staffAccessToken')
  if (redirecting || onLoginPage()) return
  redirecting = true
  uni.showToast?.({ title: message, icon: 'none' })
  uni.reLaunch({
    url: LOGIN_PAGE,
    complete: () => { redirecting = false },
  })
}
