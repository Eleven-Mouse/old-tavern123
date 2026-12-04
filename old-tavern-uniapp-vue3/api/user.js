import api from './api'

/**
 * 基本信息 
 */
export function userGetUserInfo(data) {
  return api.get('/member/user/get-info', data, { login: true })
}

export function memberBenefitSummary(data) {
  return api.get('/member/benefit/summary', data, { login: true })
}

export const memberCouponExpiryReminders = () => api.get('/member/benefit/coupon-expiry-reminders', {}, { login: true })
export const memberExpirySubscription = () => api.get('/member/benefit/expiry-subscription', {}, { login: true })
export const saveMemberExpirySubscription = data => api.put('/member/benefit/expiry-subscription', data, { login: true })
export const memberConsumptionPage = data => api.get('/member/benefit/consumption/page', data, { login: true })
export const consumptionLotteryPage = data => api.get('/consumption-lottery/page', data, { login: true })
export const consumptionLotteryDraw = id => api.post(`/consumption-lottery/draw?id=${encodeURIComponent(id)}`, {}, { login: true })
export const memberOperation = () => api.get('/member/benefit/operation', {}, { login: true })
export const memberExpiryOverview = () => api.get('/member/benefit/expiry-overview', {}, { login: true })
export const memberPointLogs = data => api.get('/member/benefit/points', data, { login: true })
export const offlineGiftCatalog = data => api.get('/score/offline/gifts', data, { login: true })
export const offlineGiftHistory = data => api.get('/score/offline/history', data, { login: true })
export const updateMemberProfile = data => api.put('/member/profile', data, { login: true })
export const bindMemberMobile = data => api.post('/member/profile/bind-mobile', data, { login: true })
export const bindMemberWechat = data => api.post('/member/profile/bind-wechat', data, { login: true })

/**
 * 获取菜单
 */
export function mineService(data) {
  return api.get('/service/list', data, { login: true })
}

/**
 * 获取内容 
 */
export function mineServiceContent(data) {
  return api.get('/service/content', data, { login: true })
}


/**
 * save 
 */
export function userEdit(data) {
  return api.post('/member/user/update-nickname', data, { login: true })
}


/**
 * balanceGetBillList 
 */
export function balanceGetBillList(data) {
  return api.get('/member/user/getBill', data, { login: true })
}




