import request from '@/config/axios'
import type { ReportQuery, ReportSummary, ReportGroup, SalesLine } from '../reporting'

export type AnalysisView = 'week' | 'month' | 'product' | 'table' | 'server' | 'detail'
export type Preset = 'today' | 'yesterday' | 'thisWeek' | 'lastWeek' | 'thisMonth' | 'lastMonth' | 'custom'
export interface AnalysisQuery extends ReportQuery {
  preset: Preset
  view: AnalysisView
  sort: 'hot' | 'slow'
  pageNo: number
  pageSize: number
}
export interface Bucket { name: string; summary: ReportSummary }
export interface Option { id: string; name: string }
export type Detail = Omit<SalesLine, 'createTime'> & { createTime: string | number; tableId?: number; productId?: number }
export interface AnalysisResult {
  startDate: string
  endDate: string
  dayStart: string
  previousStartDate: string | null
  previousEndDate: string | null
  previousQuantity: number
  summary: ReportSummary
  excludedUnknownCategoryLines: number
  trend: Bucket[]
  months: Bucket[]
  categories: Bucket[]
  hours: Bucket[]
  units: Record<string, number>
  productUnits: Record<string, Record<string, number>>
  ranking: ReportGroup[]
  options: Record<'products' | 'categories' | 'tables' | 'servers', Option[]>
  rows: (ReportGroup | Bucket | Detail)[]
  total: number
}

export const getAnalysis = (params: AnalysisQuery) => request.get<AnalysisResult>({ url: '/order/sales-analysis', params })
export const exportAnalysis = (params: Omit<AnalysisQuery, 'pageNo' | 'pageSize'>) => request.download({ url: '/order/sales-analysis/export', params })
