import request from '@/config/axios'
import type { MemberProfile } from '@/views/mall/member/user/memberProfile'

export interface OperationMember extends MemberProfile {
  memberId: number
  levelName: string
  discount: number
  expireTime?: string
  version: number
  operationId?: number
  points: number
  pendingPoints?: number
  tags: string[]
  internalTags: string[]
  publicTags: string[]
  drinks: { id: number; configId: number; remaining: number; expireTime: string }[]
}
export interface OperationRequest {
  requestId: string
  memberId: number
  action: string
  version: number
  levelId?: number
  discount: number
  expireTime?: string
  permanent: boolean
  paidAmount: number
  receipt: string
  receiptConfirmed: boolean
  giftAmount: number
  giftExpireTime?: string
  points: number
  pointsExpireTime?: string
  drinkConfigId?: number
  drinkQuantity: number
  drinkExpireTime?: string
  reason: string
  tags: string[]
  publicTags: string[]
}
export interface PointLog {
  id: number
  delta: number
  beforePoints: number
  afterPoints: number
  remaining: number
  reason: string
  operatorId?: number
  createTime: string
  expireTime?: string
  expiryOperatorId?: number
  expiryReason?: string
  expirySetTime?: string
}
export interface OfflineGift {
  id: number
  title: string
  score: number
  stock: number
  image?: string
  isSwitch: number
}
export interface Redemption {
  id: number
  title: string
  quantity: number
  totalPoints: number
  status: number
  createTime: string
}
export const getOperationPage = (params) =>
  request.get<{ list: OperationMember[]; total: number }>({ url: '/member/operation/page', params })
export const getOperationMember = (memberId: number) =>
  request.get<OperationMember>({ url: '/member/operation/get', params: { memberId } })
export const submitOperation = (data: OperationRequest) =>
  request.post<number>({ url: '/member/operation/submit', data })
export const submitIndependentOperation = (data: OperationRequest) =>
  request.post<number>({ url: '/member/operation/submit-v2', data })
export const refundOperation = (data) =>
  request.post<number>({ url: '/member/operation/refund', data })
export const getRefundRemaining = (operationId: number) =>
  request.get<number>({ url: '/member/operation/refund-remaining', params: { operationId } })
export const getOperationHistory = (params) =>
  request.get({ url: '/member/operation/history', params })
export const getOperationReminders = (days?: number) =>
  request.get<{ kind: string; benefit: import('@/api/member/gift').GiftExpiryReminderVO }[]>({
    url: '/member/operation/reminders',
    params: { days }
  })
export const getPointLogs = (params) =>
  request.get<{ list: PointLog[]; total: number }>({ url: '/member/operation/points', params })
export const revokePoints = (data) => request.post({ url: '/member/operation/points/revoke', data })
export const setPointExpiry = (data: {
  memberId: number
  grantId: number
  expireTime: string
  reason: string
}) => request.post({ url: '/member/operation/points/expiry', data })
export const preparePointHistory = (memberId: number) =>
  request.post({ url: '/member/operation/points/prepare-history', params: { memberId } })
export const getOfflineGifts = (params) =>
  request.get<{ list: OfflineGift[]; total: number }>({ url: '/score/offline/gifts', params })
export const getRedemptions = (params) =>
  request.get<{ list: Redemption[]; total: number }>({ url: '/score/offline/page', params })
export const redeemGift = (data) => request.post<number>({ url: '/score/offline/redeem', data })
export const deliverGift = (data) => request.post({ url: '/score/offline/deliver', data })
export const cancelRedemption = (data) => request.post({ url: '/score/offline/cancel', data })
export const returnGift = (data) => request.post({ url: '/score/offline/return', data })
export const saveOfflineGift = (data) => request.post({ url: '/score/offline/gift/save', data })
