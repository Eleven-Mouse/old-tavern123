import { handleSessionExpired } from '../utils/session'

const baseUrl = process.env.NODE_ENV === 'development' ? 'http://localhost:48081/app-api' : 'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com/app-api'

function request(path, method = 'GET', data) {
  const token = uni.getStorageSync('staffAccessToken')
  if (!token) return Promise.reject(Object.assign(new Error('请重新登录原员工账号'), { auth: true }))
  return new Promise((resolve, reject) => uni.request({
    url: baseUrl + '/staff/offline-order' + path, method, data, timeout: 15000,
    header: { Authorization: `Bearer ${token}` },
    success: ({ statusCode, data: body }) => {
      if (statusCode >= 200 && statusCode < 300 && body?.code === 0) return resolve(body.data)
      const code = body?.code || statusCode
      if ((statusCode === 401 || code === 401) && uni.getStorageSync('staffAccessToken') === token) {
        handleSessionExpired()
      }
      reject(Object.assign(new Error(body?.msg || '服务暂不可用，请保留原请求'), {
        auth: statusCode === 401 || code === 401,
        business: statusCode < 500 && code !== 401 && code !== 429 && !(code >= 500 && code < 600)
      }))
    },
    fail: error => reject(Object.assign(new Error('网络中断或结果未知，正在核实，请勿重复下单'), { cause: error }))
  }))
}

export const offlineContext = tableId => request(`/context/${tableId}`, 'POST')
export const offlineSubmit = data => request('/submit', 'POST', data)
export const offlineResult = requestId => request(`/${encodeURIComponent(requestId)}`)
export const offlineCancel = requestId => request(`/${encodeURIComponent(requestId)}/cancel`, 'POST')

export const offlineSubmitV2 = data => request('/v2/submit', 'POST', data)
