import request from '@/config/axios'
export interface ProductionRow { statDate: string; makerId: number; employeeName: string; cupCount: number; pendingQuantity: number }
export interface ProductionEvent { orderId: number; itemId: number; makerId: number; businessDate: string; quantity: number; unitName?: string }
export const getProductionStatistics = (params: { startDate?: string; endDate?: string }) => request.get<{ rows: ProductionRow[]; events: ProductionEvent[] }>({ url: '/order/production-statistics', params })
