import request from '@/config/axios'

export interface AnalysisQuery {
  createTime?: string[]
  categoryId?: string
  productId?: number
  tableId?: number
  serverId?: number
}

export interface ProductRankQuery extends AnalysisQuery {
  rankType?: 'hot' | 'slow'
}

const get = (url: string, params: AnalysisQuery) => request.get({ url, params })
export const getWeekSales = (params: AnalysisQuery) => get('/order/analysis/week-sales', params)
export const getMonthSales = (params: AnalysisQuery) => get('/order/analysis/month-sales', params)
export const getProducts = (params: AnalysisQuery) => get('/order/analysis/products', params)
export const getProductRank = (params: ProductRankQuery) => request.get({ url: '/order/analysis/product-rank', params })
export const getTables = (params: AnalysisQuery) => get('/order/analysis/tables', params)
export const getServers = (params: AnalysisQuery) => get('/order/analysis/servers', params)
export const getBartenderSalary = (month?: string) => request.get({ url: '/order/analysis/bartender-salary', params: { month } })
export const exportExcel = (params: AnalysisQuery) => request.download({ url: '/order/analysis/export-excel', params })
export const getBartenderCups = (params: { startDate?: string; endDate?: string }) => request.get({ url: '/order/analysis/bartender-cups', params })
export const exportBartenderCups = (params: { startDate?: string; endDate?: string }) => request.download({ url: '/order/analysis/export-bartender-cups', params })
export const exportServerCommission = (params: AnalysisQuery) => request.download({ url: '/order/analysis/export-server-commission', params })
export const exportWeeklyProductSales = (params: AnalysisQuery) => request.download({ url: '/order/analysis/export-weekly-product-sales', params })

export const getProductionCups = (params: { startDate?: string; endDate?: string }) => request.get({ url: '/order/analysis/production-cups', params })
