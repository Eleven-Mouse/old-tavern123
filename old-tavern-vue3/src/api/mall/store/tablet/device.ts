import axios from 'axios'
import { config } from '@/config/axios/config'
import type { TabletLogin, TabletOverview } from './index'
import type { TableBill } from './tableBill'

export class DeviceError extends Error {
  constructor(
    public code: number,
    message: string
  ) {
    super(message)
  }
}

// 设备凭证失效由出品屏处理，避免触发管理员令牌刷新和登录跳转。
const client = axios.create({ baseURL: config.base_url, timeout: 10000 })
const read = async <T>(
  path: string,
  token?: string,
  data?: unknown,
  signal?: AbortSignal
): Promise<T> => {
  const response = await client.request({
    url: path,
    method: data ? 'POST' : 'GET',
    data,
    signal,
    headers: {
      ...(token ? { 'X-Tablet-Token': token } : {}),
    },
    validateStatus: () => true
  })
  const body = response.data
  if (response.status === 401 || body?.code === 401)
    throw new DeviceError(401, '设备凭证无效或已撤销，请重新配对')
  if (response.status >= 400 || (body?.code !== 0 && body?.code !== 200)) {
    throw new DeviceError(body?.code || response.status, body?.msg || '暂时无法同步，请稍后重试')
  }
  return body.data
}
export const deviceLogin = (data: { deviceCode: string; pairingCode: string }) =>
  read<TabletLogin>('/tablet/login', undefined, data)
export const deviceOverview = (token: string, signal?: AbortSignal) =>
  read<TabletOverview>('/tablet/overview', token, undefined, signal)
export const deviceTableBill = (token: string, tableId: number, signal?: AbortSignal) =>
  read<TableBill>(`/tablet/table-bill?tableId=${encodeURIComponent(tableId)}`, token, undefined, signal)

export const deviceTableBillV2 = async (token: string, tableId: number, signal?: AbortSignal) => {
  const data = await read<{ bill: TableBill; batches: import('./tableBill').TableBillBatch[] }>(`/tablet/v2/table-bill?tableId=${encodeURIComponent(tableId)}`, token, undefined, signal)
  return { ...data.bill, batches: data.batches }
}
