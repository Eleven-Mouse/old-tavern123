import api from './api'

export const tableCheckoutPreview = data => api.get('/dine-order/table-checkout/preview', data, { login: false })
export const tableCheckoutOffline = data => api.post('/dine-order/table-checkout/offline', data, { login: false })
export const tableCheckoutOnline = data => api.post('/dine-order/table-checkout/online', data, { login: false })
export const tableCheckoutReconcile = data => api.post('/dine-order/table-checkout/reconcile', data, { login: false })
export const tableCheckoutSwitchOffline = data => api.post('/dine-order/table-checkout/switch-offline', data, { login: false })
export const tableCheckoutCancelOffline = data => api.post('/dine-order/table-checkout/cancel-offline', data, { login: false })

export const tableCheckoutPreviewV2 = data => api.get('/dine-order/v2/table-checkout/preview', data, { login: false })
  .then(result => ({ ...result, bill: { ...result.bill, batches: result.batches } }))
