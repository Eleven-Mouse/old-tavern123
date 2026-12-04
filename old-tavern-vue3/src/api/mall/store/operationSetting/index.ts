import request from '@/config/axios'

export interface OperationSetting {
  id?: number
  shopId: number
  openingTime: string
  closingTime: string
  orderReminderEnabled: boolean
  backupReminderEnabled: boolean
  currencyUnit: string
  popupNotificationEnabled: boolean
  smsNotificationEnabled: boolean
  wechatNotificationEnabled: boolean
}

export const get = (shopId: number) => request.get<OperationSetting>({ url: '/store/operation-setting', params: { shopId } })
export const save = (data: OperationSetting) => request.put({ url: '/store/operation-setting', data })

export interface BusinessSchedule extends OperationSetting {
  businessDayStart: string
}
export const getBusinessSchedule = (shopId: number) =>
  request.get<BusinessSchedule>({ url: '/store/business-schedule', params: { shopId } })
export const saveBusinessSchedule = (data: BusinessSchedule) =>
  request.put({ url: '/store/business-schedule', data })
