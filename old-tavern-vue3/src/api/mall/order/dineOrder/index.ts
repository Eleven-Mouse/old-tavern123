import request from '@/config/axios'

export interface DineOrderPageReqVO {
  pageNo: number
  pageSize: number
  orderState?: number
  tableId?: number
  tableCode?: string
}

export const getDineOrderPage = (params: DineOrderPageReqVO) =>
  request.get({ url: '/dine-order/page', params })
export const getOperationLog = (id: number) =>
  request.get({ url: `/dine-order/${id}/operation-log` })
export const advanceState = (
  id: number,
  data: { targetState: number; expectedVersion: number; requestId: string; reason?: string }
) => request.post({ url: `/dine-order/${id}/state`, data })
export const confirmOfflinePayment = (
  id: number,
  data: { expectedVersion: number; requestId: string }
) => request.post({ url: `/dine-order/${id}/confirm-offline-payment`, data })

export interface TableSettlementPreview {
  tableId: number
  settleable: boolean
  payableAmount: number
  orders: Array<{ id: number; orderId: string; orderState: number; expectedVersion: number; payableAmount: number }>
}

export const getTableSettlementPreview = (tableId: number) =>
  request.get<TableSettlementPreview>({ url: `/dine-order/table/${tableId}/settlement-preview` })
export const getOfflinePaymentCode = (orderId: number) =>
  request.get<string>({ url: '/dine-order/offline-payment-code', params: { orderId } })
export const confirmTableOfflinePayment = (
  tableId: number,
  data: { requestId: string; expectedVersions: Record<number, number> }
) => request.post({ url: `/dine-order/table/${tableId}/confirm-offline-payment`, data })

export interface TableOperationPreview {
  table: { id: number; tableCode: string; status: number; currentOrderId?: number }
  orders: Array<{
    id: number
    orderId: string
    stateVersion: number
    totalPrice: number
    payPrice: number
    items: Array<{
      id: number
      batchId?: number
      title: string
      spec: string
      number: number
      price: number
      making: number
      ready: number
      served: number
    }>
  }>
}

export interface TableOperationRequest {
  action: 'CHANGE' | 'MERGE' | 'SPLIT'
  sourceTableId: number
  targetTableId: number
  requestId: string
  reason: string
  expectedVersions: Record<number, number>
  orderId?: number
  itemAllocations?: Array<{ itemId: number; quantity: number; servedQuantity: number }>
}

export const getTableOperationPreview = (tableId: number) =>
  request.get<TableOperationPreview>({
    url: '/dine-order/table-operation/v2/preview',
    params: { tableId }
  })
export const operateTableByItems = (data: TableOperationRequest) =>
  request.post<number>({ url: '/dine-order/table-operation/v2', data })

export const mergeTableAndRelease = (
  data: TableOperationRequest & { expectedSourceSessionId: number; expectedTargetSessionId: number }
) => request.post<number>({ url: '/dine-order/table-operation/merge-and-release', data })
