import axios from 'axios'
import type { TabletOverview } from './index'
import type { TableBill, TableBillBatch } from './tableBill'

const app = axios.create({ baseURL: `${import.meta.env.VITE_BASE_URL || ""}/app-api`, timeout: 10000 })
const admin = axios.create({ baseURL: `${import.meta.env.VITE_BASE_URL || ""}/admin-api`, timeout: 10000 })

export class TabletStaffError extends Error {
  constructor(public code: number, message: string) { super(message) }
}

const request = async <T>(client: typeof app, url: string, method: 'GET' | 'POST', token?: string, data?: unknown, device?: string, signal?: AbortSignal): Promise<T> => {
  const response = await client.request({ url, method, data, signal, validateStatus: () => true,
    headers: { ...(token ? { Authorization: `Bearer ${token}` } : {}), ...(device ? { 'X-Tablet-Token': device } : {}) } })
  const body = response.data
  if (response.status >= 400 || (body?.code !== 0 && body?.code !== 200))
    throw new TabletStaffError(body?.code || response.status, body?.msg || '请求失败，请刷新后核对')
  return body.data
}
export const tabletStaffLogin = (username: string, password: string) =>
  request<{ accessToken: string; userId: number }>(app, '/staff/auth/login', 'POST', undefined, { username, password })
export const tabletStaffPermissions = (token: string) =>
  request<{ production: boolean; viewAll: boolean }>(app, '/staff/dine-order/permissions', 'GET', token)
export const tabletStaffLogout = (token: string) =>
  request<boolean>(admin, '/system/auth/logout', 'POST', token)
export const tabletConfirmBatch = (token: string, orderId: number, batchId: number, data: {
  targetState: number; expectedVersion: number; requestId: string
}) => request<boolean>(app, `/staff/dine-order/v2/${orderId}/batch/${batchId}/state-idempotent`, 'POST', token, data)
export const tabletConfirmOrder = (token: string, orderId: number, data: {
  targetState: number; expectedVersion: number; requestId: string
}) => request<boolean>(app, `/staff/production/orders/${orderId}/state`, 'POST', token, data)
export const tabletStaffOverview = (token: string, signal?: AbortSignal) => request<TabletOverview>(admin, '/tablet/staff/overview', 'GET', token, undefined, undefined, signal)
export const tabletStaffBill = async (token: string, tableId: number, signal?: AbortSignal) => {
  const data = await request<{ bill: TableBill; batches: TableBillBatch[] }>(app, `/staff/dine-order/v2/table/${tableId}/bill`, 'GET', token, undefined, undefined, signal)
  return { ...data.bill, batches: data.batches }
}
export const tabletStaffProduce = (token: string, orderId: number, data: {
  itemId: number; action: 'START' | 'READY'; quantity: number; expectedVersion: number; requestId: string
}) => request<boolean>(app, `/staff/production/orders/${orderId}/progress`, 'POST', token, data)
export const tabletProduce = (token: string, device: string, orderId: number, data: {
  itemId: number; action: 'START' | 'READY'; quantity: number; expectedVersion: number; requestId: string
}) => request<boolean>(app, `/staff/tablet/production/orders/${orderId}/progress`, 'POST', token, data, device)
