import { userWechatCodeLogin } from '@/api/auth'
import { useMainStore } from '@/store/store'

let pendingWechat = null
let loginVersion = 0

export function saveMemberLogin(data, expectedToken = uni.getStorageSync('accessToken') || '') {
  if (!data?.accessToken || !data.userInfo?.id) throw new Error('登录未完成，请重试')
  if ((uni.getStorageSync('accessToken') || '') !== expectedToken) throw new Error('登录身份已变化，请重试')
  const main = useMainStore()
  main.SET_MEMBER(data.userInfo)
  main.SET_TOKEN(data.accessToken)
  main.SET_OPENID(data.openId || '')
  return data
}

export function cancelWechatLogin() {
  loginVersion += 1
}

export function loginWithWechat() {
  if (!uni.getStorageSync('login-agreement-accepted')) return Promise.reject(new Error('请先阅读并勾选协议'))
  if (pendingWechat?.version === loginVersion) return pendingWechat.promise
  const version = loginVersion
  const expectedToken = uni.getStorageSync('accessToken') || ''
  const promise = (async () => {
    const result = await uni.login({ provider: 'weixin' })
    if (version !== loginVersion) throw new Error('已取消微信登录')
    if (!result?.code) throw new Error('微信登录未完成，请重试')
    const data = await userWechatCodeLogin({ code: result.code })
    if (version !== loginVersion) throw new Error('已取消微信登录')
    return saveMemberLogin(data, expectedToken)
  })().finally(() => {
    if (pendingWechat?.version === version) pendingWechat = null
  })
  pendingWechat = { version, promise }
  return promise
}

export function returnAfterMemberLogin() {
  const target = uni.getStorageSync('member-login-return')
  uni.removeStorageSync('member-login-return')
  if (typeof target === 'string' && target.startsWith('/') && !target.startsWith('//')
      && !target.startsWith('/pages-user/login/login')) {
    uni.reLaunch({ url: target })
    return
  }
  if (getCurrentPages().length > 1) uni.navigateBack()
  else uni.switchTab({ url: '/pages/menu/menu' })
}
