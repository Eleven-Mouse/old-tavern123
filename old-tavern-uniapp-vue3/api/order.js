import api from './api'

/**
 * 订单列表  
 */
export function orderTakeFoods(data) {
  return api.get('/order/list', data, { login: true })
}

/**
 * 订单创建  
 */
export function orderSubmit(data) {
  return api.post(`/order/create`, data, { login: true })
}

export function dineOrderSubmit(data) {
  return api.post(`/dine-order/submit`, data, { login: true })
}

export function dineOrderGuestSubmit(data) {
  return api.post(`/dine-order/guest/submit`, data, { login: false })
}

export function dineOrderGuestCurrent(data) {
  return api.get(`/dine-order/guest/current`, data, { login: false })
}

export function dineOrderGuestDetail(data) {
  return api.get(`/dine-order/guest/detail`, data, { login: false })
}

export function dineRequestOfflinePayment(data) {
  return api.post('/dine-order/checkout/offline', data, { login: false })
}

export function dineStartOnlinePayment(data) {
  return api.post('/dine-order/checkout/online', data, { login: false })
}

export function dineReconcilePayment(data) {
  return api.post('/dine-order/checkout/online/reconcile', data, { login: false })
}

export function dineSwitchOfflinePayment(data) {
  return api.post('/dine-order/checkout/online/switch-offline', data, { login: false })
}

export function dineCheckoutPreview(data) {
  return api.get('/dine-order/checkout/preview', data, { login: false })
}

/**
 * 我的堂食订单列表
 * scope: 0 当前订单 / 1 历史订单
 */
export function dineOrderList(data) {
  return api.get(`/dine-order/list`, data, { login: true })
}

export function dineTableBill(data) {
  return api.get('/dine-order/table-bill', data, { login: false })
}



/**
 * 订单列表  
 */
export function orderGetOrders(data) {
  return api.get(`/order/list`, data, { login: true })
}


/**
 * 计算详情 
 */
export function orderDetail(data) {
  return api.get(`/order/detail/${data}`, data, { login: true })
}



/**
 * 订单收货 
 */
export function orderReceive(data) {
  return api.post(`/order/take`, data, { login: true })
}

/**
 * 订单退款 
 */
export function orderRefund(data) {
  return api.post(`/order/refund`, data, { login: true })
}


/**
 * 订单支付 
 */
export function payUnify(data) {
  return api.post(`/order/pay`, data, { login: true })
}

/**
 * getWechatConfig 	
 */
export function getWechatConfig() {
  return api.get(`/member/wx-mp/create-jsapi-signature`, { url: location.href }, { login: true })
}

export const dineOrderV2Submit = data => api.post('/dine-order/v2/submit', data, { login: true })
export const dineOrderBenefitSubmit = data => api.post('/dine-order/v2/submit-with-benefits', data, { login: true })
export const dineOrderBenefitPreview = data => api.post('/dine-order/v2/benefit-preview', data, { login: true })
export const dineOrderV2GuestSubmit = data => api.post('/dine-order/v2/guest/submit', data, { login: false })
export const dineTableBillV2 = data => api.get('/dine-order/v2/table-bill', data, { login: false })
  .then(result => ({ ...result.bill, batches: result.batches }))
