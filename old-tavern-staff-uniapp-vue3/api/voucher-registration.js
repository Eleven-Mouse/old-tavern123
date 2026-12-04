const baseUrl = process.env.NODE_ENV === 'development' ? 'http://localhost:48081/app-api' : 'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com/app-api'
const call = (path, method = 'GET', data) => new Promise((resolve, reject) => {
  const token = uni.getStorageSync('staffAccessToken')
  if (!token) return reject(new Error('请登录原员工账号'))
  uni.request({ url: baseUrl + '/staff/voucher/registration' + path, method, data, timeout: 15000,
    header: { Authorization: `Bearer ${token}` },
    success: ({ statusCode, data: body }) => {
      if (statusCode >= 200 && statusCode < 300 && body?.code === 0) return resolve(body.data)
      reject(Object.assign(new Error(body?.msg || '登记结果未知，请先查原结果'), { business: statusCode < 500 && body?.code !== 500 }))
    }, fail: () => reject(new Error('网络中断，登记结果正在核实，请勿重复提交')) })
})
export const voucherCapabilities = () => call('/capabilities')
export const registerVoucher = data => call('', 'POST', data)
export const voucherRegistrationResult = id => call(`/${encodeURIComponent(id)}`)
