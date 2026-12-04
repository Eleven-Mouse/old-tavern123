import { VUE_APP_API_URL } from '@/config'

// 绑定是自愿操作，登录失效时留在当前页，不能自动转到手机号登录。
const request = (path, data) => {
  const credential = uni.getStorageSync('accessToken')
  return new Promise((resolve, reject) => uni.request({
    url: `${VUE_APP_API_URL}/customer-attribution/${path}`,
    method: data ? 'POST' : 'GET', data,
    header: credential ? { Authorization: `Bearer ${credential}` } : {},
    success: ({ statusCode, data: body }) => {
      if (statusCode >= 200 && statusCode < 300 && body?.code === 0) return resolve(body.data)
      const error = new Error(body?.msg || '读取失败，请重试')
      error.code = statusCode === 401 ? 401 : body?.code
      if (error.code === 401 && credential === uni.getStorageSync('accessToken')) uni.removeStorageSync('accessToken')
      reject(error)
    }, fail: reject
  }))
}
export const myAttribution = () => request('mine')
export const previewAttribution = token => request('preview', { token })
export const bindAttribution = token => request('bind', { token })
