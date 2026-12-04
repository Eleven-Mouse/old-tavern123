import { handleSessionExpired } from '@/utils/session'

const baseUrl = process.env.NODE_ENV === 'development' ? 'http://localhost:48081/app-api' : 'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com/app-api'

export const staffWebSocketUrl = () => `${baseUrl.replace(/^http/, 'ws').replace('/app-api', '/infra/ws')}?token=${encodeURIComponent(uni.getStorageSync('staffAccessToken') || '')}`
export const staffSecureWebSocketUrl = () => baseUrl.replace(/^http/, 'ws').replace('/app-api', '/staff/ws')

function request(url, { method = 'GET', data, auth = true } = {}) {
  const token = uni.getStorageSync('staffAccessToken')
  return new Promise((resolve, reject) => {
    uni.request({
      url: baseUrl + url,
      method,
      data,
      header: auth && token ? { Authorization: `Bearer ${token}` } : {},
      success: ({ data: body, statusCode }) => {
        if (statusCode === 401 || body.code === 401) {
          // 仅当本地 token 与发起请求时一致才视为会话失效，避免重新登录后被旧请求的迟到 401 再次踢回登录页
          if (uni.getStorageSync('staffAccessToken') === token) handleSessionExpired()
          return reject(new Error('登录已失效'))
        }
        if (statusCode >= 200 && statusCode < 300 && body.code === 0) return resolve(body.data)
        uni.showToast({ title: body.msg || '请求失败', icon: 'none' })
        const error = new Error(body.msg || '请求失败')
        error.code = body.code || statusCode
        reject(error)
      },
      fail: reject,
    })
  })
}

export const staffLogin = data => request('/staff/auth/login', { method: 'POST', data, auth: false })
export const staffTableList = () => request('/staff/table/list')
export const staffGoods = shopId => request(`/product/products?shopId=${shopId}`, { auth: false })
export const staffSubmitDineOrder = data => request('/staff/dine-order/submit', { method: 'POST', data })
export const staffAddDineItems = data => request('/staff/dine-order/add-items', { method: 'POST', data })
export const staffSubmitMemberOrder = data => request('/staff/dine-order/submit-with-member', { method: 'POST', data })
export const staffAddMemberItems = data => request('/staff/dine-order/add-items-with-member', { method: 'POST', data })
export const staffBindOrderMember = (id, data) => request(`/staff/dine-order/${id}/bind-member`, { method: 'POST', data })
export const staffWorkbenchSummary = () => request('/staff/dine-order/summary')
export const staffPersonalSummary = () => request('/staff/workbench/summary')
export const staffPersonalOrders = (view, pageNo = 1) => request(`/staff/workbench/orders?view=${view}&pageNo=${pageNo}&pageSize=10`)
export const staffPersonalOrderDetail = id => request(`/staff/workbench/orders/${id}`)
export const staffOrderPermissions = () => request('/staff/dine-order/permissions')
export const staffOrderSnapshot = id => request(`/staff/dine-order/${id}`)
export const staffProductionProgress = id => request(`/staff/production/orders/${id}`)
export const staffServeItem = (id, data) => request(`/staff/production/orders/${id}/serve-item`, { method: 'POST', data })
export const staffTableServingContext = (tableId) => request(`/staff/production/tables/${tableId}/serving-context`)
export const staffServeTable = (tableId, data) => request(`/staff/production/tables/${tableId}/serve-all`, { method: 'POST', data })
export const staffProduceItem = (id, data) => request(`/staff/production/orders/${id}/progress`, { method: 'POST', data })
export const staffProductionState = (id, data) => request(`/staff/production/orders/${id}/state`, { method: 'POST', data })
export const staffProductionItemOp = (id, data) => request(`/staff/production/orders/${id}/item-op`, { method: 'POST', data })
export const staffAdjustItemV2 = (id, data) => request(`/staff/production/orders/${id}/item-op-v2`, { method: 'POST', data })
export const staffProductionRedeem = (id, data) => request(`/staff/production/orders/${id}/drink-benefit/redeem`, { method: 'POST', data })
export const staffTableOrderSnapshot = tableId => request(`/staff/dine-order/table/${tableId}`)
export const staffTableOverview = tableId => request(`/staff/dine-order/table/${tableId}/overview`)
export const staffTableOperationPreview = tableId => request(`/staff/dine-order/table-operation/preview?tableId=${tableId}`)
export const staffTableOperation = data => request('/staff/dine-order/table-operation', { method: 'POST', data })
export const staffTableMergeRelease = data => request('/staff/dine-order/table-operation/merge-and-release', { method: 'POST', data })
export const staffTableClear = data => request('/staff/table/clear', { method: 'POST', data })
export const staffTableClearV2 = data => request('/staff/dine-order/table-operation/clear-v2', { method: 'POST', data })
export const staffTableBill = tableId => request(`/staff/dine-order/table/${tableId}/bill`)
export const staffTableCheckoutPreview = tableId => request(`/staff/dine-order/table/${tableId}/checkout/preview`)
export const staffConfirmTableOffline = (tableId, data) => request(`/staff/dine-order/table/${tableId}/checkout/confirm-offline`, { method: 'POST', data })
export const staffPaymentAssistance = () => request('/staff/payment-assistance')
export const staffClaimPaymentAssistance = id => request(`/staff/payment-assistance/${id}/claim`, { method: 'POST' })
export const staffAdvanceOrderState = (id, data) => request(`/staff/dine-order/${id}/state`, { method: 'POST', data })
export const staffConfirmOfflinePayment = (id, data) => request(`/staff/dine-order/${id}/confirm-offline-payment`, { method: 'POST', data })
export const staffVoucherPreCheck = data => request('/staff/voucher/pre-check', { method: 'POST', data })
export const staffVoucherCheck = data => request('/staff/voucher/check', { method: 'POST', data })
export const staffVoucherHistory = () => request('/staff/voucher/history')
export const staffOrderItemOp = (id, data) => request(`/staff/dine-order/${id}/item-op`, { method: 'POST', data })
export const staffDrinkBenefits = (id, itemId) => request(`/staff/dine-order/${id}/drink-benefits?itemId=${itemId}`)
export const staffRedeemDrinkBenefit = (id, data) => request(`/staff/dine-order/${id}/drink-benefit/redeem`, { method: 'POST', data })
export const staffSettlementPreview = id => request(`/staff/dine-order/${id}/settlement-preview`)
export const staffOfflinePaymentCode = orderId => request(`/staff/dine-order/offline-payment-code?orderId=${orderId}`)
export const staffFindMember = params => request(`/staff/member/find?${Object.entries(params).filter(([, value]) => value).map(([key, value]) => `${key}=${encodeURIComponent(value)}`).join('&')}`)
export const staffBirthdayGifts = memberCode => request(`/staff/member/birthday-gifts?memberCode=${encodeURIComponent(memberCode)}`)
export const staffExpiryReminders = () => request('/staff/member/expiry-reminders')
export const staffCouponExpiryReminders = () => request('/staff/member/coupon-expiry-reminders')
export const staffOperationReminders = () => request('/staff/member/operation-reminders')
export const staffMemberConsumption = (memberCode, pageNo = 1) => request(`/staff/member/consumption/page?memberCode=${encodeURIComponent(memberCode)}&pageNo=${pageNo}&pageSize=5`)

export const staffIssueCustomerInvitation = () => request('/staff/customer-attribution/invitation', { method: 'POST' })
export const staffCustomerInvitationCode = token => request('/staff/customer-attribution/code', { method: 'POST', data: { token } })

export const staffTableBillV2 = tableId => request(`/staff/dine-order/v2/table/${tableId}/bill`)
  .then(result => ({ ...result.bill, batches: result.batches }))
export const staffBatchState = (orderId, batchId, data) => request(`/staff/dine-order/v2/${orderId}/batch/${batchId}/state`, { method: 'POST', data })
export const staffBatchStateIdempotent = (orderId, batchId, data) => request(`/staff/dine-order/v2/${orderId}/batch/${batchId}/state-idempotent`, { method: 'POST', data })

export const staffBindBatchMember = (id, batchId, data) => request(`/staff/dine-order/v2/${id}/batch/${batchId}/bind-member`, { method: 'POST', data })

export const staffGiftRequests = id => request(`/staff/dine-order/${id}/gift-requests`)
export const staffRequestGift = (id, data) => request(`/staff/dine-order/${id}/gift-requests`, { method: 'POST', data })
export const staffReviewGift = (id, giftId, data) => request(`/staff/dine-order/${id}/gift-requests/${giftId}/review`, { method: 'POST', data })

export const staffPayrollList = () => request('/staff/payroll/me')
export const staffPayrollDetail = id => request(`/staff/payroll/me/${id}`)
export const staffPayrollPerformance = data => request('/staff/payroll/me/performance', { data })
export const staffMemberPerformance = data => request('/staff/payroll/me/member-performance', { data })
export const staffPayrollFeedback = (id, issue, data) => request(`/staff/payroll/me/${id}/${issue ? 'issues' : 'check'}`, { method: 'POST', data })
