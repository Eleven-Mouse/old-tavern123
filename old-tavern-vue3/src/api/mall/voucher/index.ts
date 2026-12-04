import request from '@/config/axios'

export interface VoucherPageReqVO { pageNo: number; pageSize: number; platform?: string; tableCode?: string }
export const getVoucherPage = (params: VoucherPageReqVO) => request.get({ url: '/voucher/page', params })
export const cancelRedeem = (data: { redeemLogId: number; reason: string; requestId: string }) => request.post({ url: '/voucher/redeem/cancel', data })
export const importVoucher = (data: FormData) => request.upload({ url: '/voucher/import', data })
export const exportVoucher = (params: VoucherPageReqVO) => request.download({ url: '/voucher/export', params })
export const getVoucherStats = () => request.get({ url: '/voucher/stats' })

export interface VoucherReconciliationFilters {
  platform?: string
  operatorId?: number
  tableCode?: string
  action?: number
  startTime?: string
  endTime?: string
}
export interface VoucherReconciliationQuery extends VoucherReconciliationFilters {
  pageNo: number
  pageSize: number
}
export interface VoucherReconciliationRow {
  id: number
  voucherCheckId: number
  voucherCodeMasked: string
  platform?: string
  productName?: string
  verifyStatus?: number
  orderId?: number
  orderNo?: string
  shopId?: number
  tableCode?: string
  tableSource: string
  action: number
  amount: number
  operatorId?: number
  reason?: string
  platformRequestId?: string
  createTime?: number
  resultLabel: string
  associationNote: string
}
export interface VoucherReconciliationSummary {
  recordCount: number
  pendingCount: number
  pendingAmount: number
  redeemLogCount: number
  redeemLogAmount: number
  cancelLogCount: number
  cancelLogAmount: number
}
export interface VoucherReconciliationResult {
  list: VoucherReconciliationRow[]
  total: number
  summary: VoucherReconciliationSummary
}
export const getVoucherReconciliationPage = (params: VoucherReconciliationQuery) =>
  request.get<VoucherReconciliationResult>({ url: '/voucher/reconciliation/page', params })
export const exportVoucherReconciliation = (params: VoucherReconciliationFilters) =>
  request.download({ url: '/voucher/reconciliation/export', params })
