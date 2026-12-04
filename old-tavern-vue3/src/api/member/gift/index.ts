import request from '@/config/axios'

export interface GiftPageReqVO extends PageParam {
  memberId?: number
  status?: number
  expireTime?: string[]
}

export interface GiftCreateReqVO {
  requestId?: string
  memberId: number
  source: number
  amount: number
  expireTime: string
  reason: string
}

export interface BenefitConfigVO {
  id?: number
  benefitType: number
  name: string
  content: string
  drinkProductId?: number
  birthdayGiftAmount?: number
  birthdayValidDays?: number
  status: number
  sort: number
}

export interface MemberTagVO {
  id: number
  memberId: number
  tag: string
}

export interface GiftExpiryReminderVO {
  id: number
  memberId: number
  amount: number
  remainAmount: number
  reason: string
  expireTime: string
  days: number
}

export interface ExpiryNoticeLogVO {
  id: number; memberId: number; kind: string; benefitId: number; channel: string
  expireTime: string; reminderDays: number; status: number; channelLogId?: number; errorCode?: string; createTime: string
}

export interface MemberConsumptionVO {
  order: {
    orderId: number; orderNo: string; shopName: string; tableCode: string; consumedAt: string | null
    paidAmount: number; amountSource: string; cupCount: number
    discountAmount: number; promotionAmount: number; couponAmount: number; voucherAmount: number
  }
  benefits: { type: number; value: string | null }[]
}

export interface MemberBenefitSummaryVO {
  memberId: number; memberCode: string; nickname: string; levelName: string; discount: number; giftRemain: number
  tags: string[]; expiringGifts: { remainAmount: number; expireTime: string }[]
  birthdayGifts: { remainAmount: number; expireTime: string; reason: string }[]
  benefits: { type: number; name: string; content: string }[]
}

export const getGiftPage = (params: GiftPageReqVO) => request.get({ url: '/member/gift/page', params })
export const createGift = (data: GiftCreateReqVO) => request.post({ url: '/member/gift/create', data })
export const getExpiringGifts = (days: 1 | 3 | 7) => request.get({ url: '/member/gift/expiring', params: { days } })
export const getGiftExpiryReminders = (days?: number) => request.get<GiftExpiryReminderVO[]>({ url: '/member/gift/expiry-reminders', params: { days } })
export const getCouponExpiryReminders = (days?: number) => request.get<GiftExpiryReminderVO[]>({ url: '/member/gift/coupon-expiry-reminders', params: { days } })
export const getExpiryNoticeConfig = () => request.get<{ smsEnabled: boolean; wechatEnabled: boolean }>({ url: '/member/gift/expiry-notice-config' })
export const getExpiryNoticeLog = (params: PageParam) => request.get({ url: '/member/gift/expiry-notice-log', params })
export const getMemberConsumptionPage = (params: PageParam & { memberId: number }) =>
  request.get<{ list: MemberConsumptionVO[]; total: number }>({ url: '/member/gift/consumption/page', params })
export const getBenefitLogPage = (params: PageParam & { memberId?: number; orderId?: number; createTime?: string[] }) => request.get({ url: '/member/gift/benefit-log', params })
export const getMemberTags = (memberId: number) =>
  request.get<MemberTagVO[]>({ url: '/member/gift/tags', params: { memberId } })
export const setMemberTags = (data: { memberId: number; tags: string[]; version?: number }) => request.post({ url: '/member/gift/tag/set', data })
export const getBenefitConfigs = () => request.get({ url: '/member/gift/benefit/list' })
export const saveBenefitConfig = (data: BenefitConfigVO) => request.post({ url: '/member/gift/benefit/save', data })
export const saveDrinkBenefitConfig = (data: BenefitConfigVO) => request.post({ url: '/member/gift/benefit/drink/save', data })
export const getMemberBenefitSummary = (memberId: number) => request.get<MemberBenefitSummaryVO>({ url: '/member/gift/summary', params: { memberId } })
