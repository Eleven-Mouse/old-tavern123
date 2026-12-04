import request from '@/config/axios'

export interface Order {
  id: number
  uid: number
  dineModel?: number
  orderId: string
  tableId: number
  tableCode: string
  shopName: string
  orderState: number
  stateVersion: number
  paid: number
  payType: string
  totalPrice: number
  totalNum: number
  deductionPrice: number
  couponPrice: number
  voucherAmount: number
  giftAmount: number
  payableAmount: number
  createTime: string
  payOfflineTime: string
  mark: string
}
export interface Item {
  id: number
  title: string
  spec: string
  number: number
  price: number
}
export interface Log {
  id: number
  oid: number
  changeTime: string
  changeType: string
  operatorId: number
  reason: string
  changeMessage: string
}
export interface Query {
  pageNo: number
  pageSize: number
  orderId?: string
  tableCode?: string
  memberId?: number
  orderState?: number
  oid?: number
  changeType?: string
  operatorId?: number
  startTime?: string
  endTime?: string
}
export interface Dashboard {
  turnover: number
  orderCount: number
  activeTableCount: number
  producingCount: number
  waitSettlementCount: number
}
export type Operation = 'REFUND' | 'GIFT' | 'PRICE' | 'ROUND'
export interface OperationRequest {
  op: Operation
  itemId?: number
  price?: number
  reason: string
  expectedVersion: number
  requestId: string
}
const url = '/dine-order/manage'
export const page = (params: Query): Promise<{ list: Order[]; total: number }> => request.get({ url: `${url}/page`, params })
export const dashboard = (): Promise<Dashboard> => request.get({ url: `${url}/dashboard` })
export const detail = (id: number): Promise<{ order: Order; items: Item[]; payable: number }> => request.get({ url: `${url}/${id}` })
export const logs = (params: Query): Promise<{ list: Log[]; total: number }> => request.get({ url: `${url}/logs`, params })
export const operate = (id: number, data: OperationRequest) => request.post({ url: `${url}/${id}/operation`, data })
export const exportOrders = (params: Query) => request.download({ url: `${url}/export`, params })
export const states = [
  { value: 10, label: '待确认' }, { value: 20, label: '已下单' },
  { value: 30, label: '制作中' }, { value: 40, label: '已出品' },
  { value: 50, label: '已上桌' }, { value: 60, label: '待结账' },
  { value: 70, label: '已结账' }, { value: -10, label: '已取消' }, { value: -20, label: '退单' }
]
export const stateLabel = (value: number) => states.find((s) => s.value === value)?.label ?? '未知'
export const operationLabels = {
  ITEM_REFUND: '退单', ITEM_GIFT: '赠饮', ITEM_PRICE: '改价', ITEM_ROUND: '抹零',
  DINE_STATE: '状态变更', OFFLINE_PAYMENT: '线下收款',
  PRODUCTION: '出品记录', PRODUCTION_START: '开始制作', PRODUCTION_READY: '制作完成',
  DINE_BATCH_REQUEST: '批次状态变更',
  GIFT_REQUEST: '赠饮申请', GIFT_APPROVED: '赠饮通过', GIFT_REJECTED: '赠饮驳回'
}

export interface Batch { id: number; batchNo: number; state: number; remark: string; createTime: string; originalAmount: number; payableAmount: number }
export const detailV2 = (id: number): Promise<{ order: Order; items: Item[]; payable: number; batches: Batch[] }> => request.get({ url: `${url}/v2/${id}` })

export const advanceBatch = (id: number, batchId: number, data: { targetState: number; expectedVersion: number; requestId: string }) =>
  request.post({ url: `${url}/v2/${id}/batch/${batchId}/state`, data })
