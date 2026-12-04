import api from './api'

/**
 * 扫桌码识别（空台自动开台），无需登录
 */
export function tableScan(qrToken) {
  return api.get('/store/table/scan', { qrToken }, { login: false })
}

export function tableList(shopId) {
  return api.get('/store/table/list', { shopId }, { login: false })
}
