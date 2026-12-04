import request from '@/config/axios'

export interface KitchenPrintTask {
  id: number
  orderId: number
  batchId: number
  originalTaskId?: number
  state: string
  operatorId?: number
  reason?: string
  createTime?: number
  updateTime?: number
}

export const getKitchenPrintTasks = (params: { pageNo: number; pageSize: number; state?: string }) =>
  request.get<{ list: KitchenPrintTask[]; total: number }>({ url: '/order/kitchen-print/page', params })

export const reprintKitchenTask = (id: number, data: { requestId: string; reason: string }) =>
  request.post<number>({ url: `/order/kitchen-print/${id}/reprint`, data })
