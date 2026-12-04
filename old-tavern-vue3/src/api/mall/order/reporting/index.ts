import request from '@/config/axios'

export interface ReportQuery {
  shopId?: number
  startDate?: string
  endDate?: string
  productId?: number
  categoryId?: string
  tableId?: number
  serverId?: number
  period: 'range' | 'week' | 'month'
}
export interface ReportSummary {
  orderCount: number
  quantity: number
  cupCount: number
  unknownUnitQuantity: number
  missingCostLines: number
  unallocatedLines: number
  salesAmount: number | null
  knownSalesAmount: number
  costAmount: number | null
  grossProfit: number | null
}
export interface ReportGroup { id: number; name: string; summary: ReportSummary; averageAmount: number | null; peakHour: number | null; customerCount: number; bindingEventCount: number }
export interface SalesLine {
  itemId?: number
  orderNo: string
  createTime: number
  title?: string
  spec?: string
  quantity?: number
  tableCode?: string
  serverId?: number
  categoryId?: string
  unitName?: string
  originalAmount: number | null
  salesAmount: number | null
  costAmount: number | null
  grossProfit: number | null
  amountSource: string
  dataNote: string
}
export interface SalesReport {
  startDate: string
  endDate: string
  dayStart: string
  lines: SalesLine[]
  summary: ReportSummary
  products: ReportGroup[]
  tables: ReportGroup[]
  servers: ReportGroup[]
  previousProducts: ReportGroup[]
  excludedUnknownCategoryLines: number
}
export interface PayrollRow {
  month: string
  statDate?: string
  makerId: number
  workDays: number
  cupCount: number
  baseAmount: number
  tierAmount: number
  totalAmount: number
}
export interface PayrollReport {
  startDate: string
  endDate: string
  daily: PayrollRow[]
  monthly: PayrollRow[]
  unknownUnitQuantity: number
  legacyQuantity: number
}
export const getSalesReport = (params: ReportQuery) => request.get<SalesReport>({ url: '/order/reporting/sales', params })
export const getPayrollReport = (params: ReportQuery) => request.get<PayrollReport>({ url: '/order/reporting/salary', params })
export const exportSalesReport = (params: ReportQuery & { view: 'detail' | 'product' | 'table' | 'server' }) => request.download({ url: '/order/reporting/sales/export', params })
export const exportPayrollReport = (params: ReportQuery & { view: 'daily' | 'monthly' }) => request.download({ url: '/order/reporting/salary/export', params })
