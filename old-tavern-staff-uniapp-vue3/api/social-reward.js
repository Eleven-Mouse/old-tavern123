const baseUrl = process.env.NODE_ENV === 'development' ? 'http://localhost:48081/app-api' : 'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com/app-api'
const prefix = '/staff/social-reward'
function send(path, method = 'GET', data, filePath) {
  const token = uni.getStorageSync('staffAccessToken')
  return new Promise((resolve, reject) => {
    if (!token) return reject(new Error('请先登录员工账号'))
    const options = {
      url: baseUrl + prefix + path, header: { Authorization: `Bearer ${token}` },
      success: response => {
        if (uni.getStorageSync('staffAccessToken') !== token) return reject(new Error('账号已切换，请重新操作'))
        let body
        try { body = typeof response.data === 'string' ? JSON.parse(response.data) : response.data } catch { return reject(new Error('上传响应异常，请重试')) }
        if (response.statusCode === 401 || body?.code === 401) { uni.removeStorageSync('staffAccessToken'); return reject(new Error('登录已失效，请重新登录')) }
        if (response.statusCode >= 200 && response.statusCode < 300 && body?.code === 0) return resolve(body.data)
        reject(new Error(body?.msg || '操作失败，请重试'))
      },
      fail: () => reject(new Error('网络异常，请核对记录后重试')),
    }
    if (filePath) uni.uploadFile({ ...options, filePath, name: 'file' })
    else uni.request({ ...options, method, data })
  })
}
export const socialActivities = () => send('/activities')
export const socialRecords = () => send('/submissions')
export const socialUpload = filePath => send('/evidence', 'POST', undefined, filePath)
export const socialSubmit = data => send('/submissions', 'POST', data)
export const socialDetail = id => send(`/submissions/${id}`)
