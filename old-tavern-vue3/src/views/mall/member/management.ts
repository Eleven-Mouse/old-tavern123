import dayjs from 'dayjs'

export const formatMemberTime = (value?: string | null) =>
  value ? dayjs(value).format('YYYY-MM-DD HH:mm:ss') : '—'
export const formatMemberAmount = (value?: string | number | null) =>
  value == null || value === '' ? '—' : Number(value).toFixed(2)
export const rangeDefaultTime: [Date, Date] = [
  new Date(2000, 0, 1, 0, 0, 0),
  new Date(2000, 0, 1, 23, 59, 59)
]

export interface MemberLevel {
  id?: number
  level?: number
  name: string
  discount?: number
  upgradeCondition?: string | number
  icon?: string
  remark?: string
}
export interface GiftRecord {
  id: number
  memberId: number
  source: number
  amount: number
  remainAmount: number
  status: number
  expireTime: string
  reason: string
}
export interface BenefitLog {
  id: number
  memberId: number
  orderId?: number
  benefitType: number
  value: string
  operatorId?: number
  remark?: string
  createTime: string
}
