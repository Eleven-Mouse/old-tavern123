import request from '@/config/axios'

export interface Reservation {
  id: number
  memberId: number
  shopId: number
  reservationType: number
  tableId?: number
  arriveTime: string
  partySize?: number
  productItems?: string
  contactMobile?: string
  remark?: string
  status: number
  confirmedBy?: number
  confirmedTime?: string
  cancelReason?: string
  priority: number
  createTime: string
}

export interface Query {
  pageNo: number
  pageSize: number
  memberId?: number
  status?: number
}

const url = '/store/reservation'
export const page = (params: Query): Promise<{ list: Reservation[]; total: number }> => request.get({ url: `${url}/page`, params })
export const confirm = (id: number) => request.post({ url: `${url}/${id}/confirm` })
export const arrive = (id: number) => request.post({ url: `${url}/${id}/arrive` })
export const cancel = (id: number, reason: string) => request.post({ url: `${url}/${id}/cancel`, params: { reason } })

export const typeLabel = (value: number) => ({ 1: '仅桌台', 2: '仅酒品/套餐', 3: '桌台 + 酒品' })[value] || '未知'
export const statusLabel = (value: number) => ({ 0: '待确认', 1: '已确认', 2: '已到店', 3: '已取消' })[value] || '未知'
