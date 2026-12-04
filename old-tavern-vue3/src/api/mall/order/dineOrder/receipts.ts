import request from '@/config/axios'

export interface ReceiptQuery {
  pageNo: number
  pageSize: number
  orderId?: string
  tableCode?: string
  payType?: string
  startTime?: string
  endTime?: string
}

export interface Receipt {
  orderId: string
  shopName: string
  tableCode: string
  amount: number
  payType: string
  payTypeLabel: string
  paidTime: string
  operatorId?: number
  amountSource: string
}

export interface ReceiptSummary {
  count: number
  amount: number
  offlineAmount: number
  wechatAmount: number
  alipayAmount: number
}

export interface ReceiptPage {
  list: Receipt[]
  total: number
  summary: ReceiptSummary
}

const url = '/dine-order/receipts'
export const page = (params: ReceiptQuery): Promise<ReceiptPage> => request.get({ url: `${url}/page`, params })
export const exportReceipts = (params: ReceiptQuery) => request.download({ url: `${url}/export`, params })
