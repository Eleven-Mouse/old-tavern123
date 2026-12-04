export interface TableBillItem {
  id: number
  title: string
  spec: string
  number: number
  unitPrice: number
  lineAmount: number
  image: string
  remark: string
}
export interface TableBillOrder {
  orderNo: string
  state: number
  paid: boolean
  onlinePending: boolean
  payableAmount: number
  remark: string
  items: TableBillItem[]
}
export interface TableBill {
  tableId: number
  tableCode: string
  quantity: number
  originalAmount: number
  discountAmount: number
  paidAmount: number
  unpaidAmount: number
  onlinePendingAmount: number
  orders: TableBillOrder[]
}

export interface TableBillBatch {
  batchId: number
  batchNo: number
  orderNo: string
  state: number
  remark: string
  createTime: string
  originalAmount: number
  payableAmount: number
  items: TableBillItem[]
  submittedItems?: TableBillItem[]
}
export interface TableBillV2 extends TableBill { batches: TableBillBatch[] }
