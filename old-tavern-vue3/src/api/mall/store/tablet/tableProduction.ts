import axios from 'axios'
import { TabletStaffError } from './staff'

export type ProductionAction = 'START' | 'READY'
export interface TableProductionLine {
  orderId: number
  stateVersion: number
  itemId: number
  batchId: number | null
  batchState: number
  title: string
  spec: string
  remark: string | null
  number: number
  pending: number
  making: number
  ready: number
  served: number | null
  waitingToServe: number | null
  eligible: boolean
}
export interface TableProductionContext {
  requestedTableId: number
  tableId: number
  tableCode: string
  businessSessionId: number | null
  tableGroup: number[]
  orders: { orderId: number; stateVersion: number; state: number }[]
  lines: TableProductionLine[]
  contextRevision: string
  generatedAt: number
  waitingConfirmation: number
  pending: number
  making: number
  waitingToServe: number | null
  disabledReason: string
}
export interface TableProductionRequest {
  action: ProductionAction
  businessSessionId: number
  contextRevision: string
  requestId: string
}
export interface TableProductionResult {
  requestId: string
  action: ProductionAction
  tableId: number
  tableCode: string
  businessSessionId: number
  operatorId: number
  completedTime: string
  quantity: number
  lines: { orderId: number; itemId: number; quantity: number }[]
}
export interface PendingTableProduction {
  tableId: number
  data: TableProductionRequest
}

const client = axios.create({ baseURL: `${import.meta.env.VITE_BASE_URL || ''}/app-api`, timeout: 10000 })
const request = async <T>(token: string, path: string, data?: TableProductionRequest, signal?: AbortSignal): Promise<T> => {
  const response = await client.request({ url: `/staff/production/${path}`, method: data ? 'POST' : 'GET',
    data, signal, headers: { Authorization: `Bearer ${token}` }, validateStatus: () => true })
  const body = response.data
  if (response.status >= 400 || (body?.code !== 0 && body?.code !== 200))
    throw new TabletStaffError(body?.code || response.status, body?.msg || '请求失败，请核对结果')
  return body.data
}
export const tableProductionContext = (token: string, tableId: number, signal?: AbortSignal) =>
  request<TableProductionContext>(token, `tables/${tableId}/context`, undefined, signal)
export const tableProductionBulk = (token: string, tableId: number, data: TableProductionRequest) =>
  request<TableProductionResult>(token, `tables/${tableId}/progress-bulk`, data)
export const tableProductionResult = (token: string, requestId: string) =>
  request<TableProductionResult | null>(token, `requests/${encodeURIComponent(requestId)}`)
