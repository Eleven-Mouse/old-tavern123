import request from '@/config/axios'

export interface ProductionReviewRow {
  event: { id: number; orderId: number; itemId: number; productId: number; spec?: string; makerId: number; quantity: number; unitName?: string; dayStart: string }
  employeeName: string; orderNo?: string; title: string; issues: string[]; sourceVersion: string
  completedTime: string; businessDate: string; correctedBusinessDate: string; correctionTime?: string
  correction?: { operatorId: number; reason: string; beforeData: string; afterData: string }
}
export const getProductionReview = (params: { startDate: string; endDate: string; makerId: number }) =>
  request.get<ProductionReviewRow[]>({ url: '/order/production-review', params })
export const getProductionDetails = (params: { startDate: string; endDate: string; makerId: number }) =>
  request.get<ProductionReviewRow[]>({ url: '/order/production-review/details', params })
export const correctProduction = (id: number, data: { requestId: string; sourceVersion: string; unitName: string; reason: string }) =>
  request.post<boolean>({ url: `/order/production-review/${id}/correct`, data })
