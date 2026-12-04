import request from '@/config/axios'

export interface Reminder {
  id: number
  shopId: number
  orderId: number
  type: string
  title: string
  content: string
  status: number
  triggerTime: string
  handlerId?: number
  handleRemark?: string
  handleTime?: string
}

export const page = (params: { pageNo: number; pageSize: number; status?: number }) =>
  request.get<{ list: Reminder[]; total: number }>({ url: '/store/operation-reminder/page', params })
export const unreadCount = () => request.get<number>({ url: '/store/operation-reminder/unread-count' })
export const read = (id: number) => request.post({ url: `/store/operation-reminder/${id}/read` })
export const handle = (id: number, remark: string) => request.post({ url: `/store/operation-reminder/${id}/handle`, data: { remark } })
