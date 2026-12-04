import request from '@/config/axios'

export interface Device { id: number; deviceCode: string; name: string; shopId: number; revoked: boolean; expires?: string }
export interface Pairing { pairingCode: string; expires: string }
export const pair = (data: { deviceCode: string; name: string; shopId: number }) => request.post<Pairing>({ url: '/tablet/devices/pair', data })
export const list = () => request.get<Device[]>({ url: '/tablet/devices' })
export const listActive = () => request.get<Device[]>({ url: '/tablet/devices/active' })
export const revoke = (id: number) => request.post({ url: `/tablet/devices/${id}/revoke` })
export interface TabletLogin { token: string; shopId: number; expires: string }
export interface TabletItem { batchId: number | null; batchState: number | null; serviceTags?: string; id: number; title: string; spec: string; number: number; remark: string; image?: string; ingredients?: string; ingredientImages?: string[]; processImages?: string[]; processSteps?: string; making: number; ready: number }
export interface TabletExpiry { id: number; remainAmount: number; expireTime: string; days: number }
export interface TabletVoucher { id: number; platform: string; usedAmount: number; status: number; verifyStatus: number; action: number }
export interface TabletOrder { id: number; orderState: number; dineModel: number | null; stateVersion: number; timeout: boolean; createTime: string; mark?: string; items: TabletItem[]; gifts: TabletExpiry[]; coupons: TabletExpiry[]; vouchers: TabletVoucher[] }
export interface TabletTable { id: number; tableCode: string; areaName: string; status: number; orders: TabletOrder[] }
export interface TabletOverview { shopId: number; revision: string; generatedAt: number; timeoutMinutes: number; tables: TabletTable[] }
export const login = (data: { deviceCode: string; pairingCode: string }) =>
  request.post<TabletLogin>({ url: '/tablet/login', data, headers: { isToken: false } })
export const overview = (token: string) =>
  request.get<TabletOverview>({ url: '/tablet/overview', headers: { isToken: false, 'X-Tablet-Token': token } })
