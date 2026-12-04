import request from '@/config/axios'

export interface Activity {
  id?: number
  shopId?: number
  title: string
  requirements: string
  rewardAmount: number
  startDate: string
  endDate: string
  enabled: boolean
  version?: number
}
export interface Submission {
  id: number
  employeeId: number
  activityId: number
  activityTitle: string
  requirements: string
  rewardAmount: number
  businessDate: string
  note?: string
  status: number
  reviewerId?: number
  reviewTime?: string
  reviewReason?: string
}
export interface Query { shopId?: number; startDate?: string; endDate?: string; employeeId?: number; activityId?: number; status?: number }
export interface Summary { employeeId: number; pendingCount: number; approvedCount: number; rejectedCount: number; rewardAmount: number }
export interface Report { employees: Summary[]; lines: Submission[] }
export const getActivities = (shopId?: number): Promise<Activity[]> => request.get({ url: '/order/social-reward/activities', params: { shopId } })
export const saveActivity = (data: Activity & { expectedVersion?: number }): Promise<number> => request.post({ url: '/order/social-reward/activities', data })
export const getReport = (params: Query): Promise<Report> => request.get({ url: '/order/social-reward/report', params })
export const getDetail = (id: number, shopId?: number): Promise<{ submission: Submission; fileUrl: string | null }> => request.get({ url: `/order/social-reward/submissions/${id}`, params: { shopId } })
export const review = (id: number, data: { shopId?: number; approved: boolean; reason?: string }): Promise<boolean> => request.post({ url: `/order/social-reward/submissions/${id}/review`, data })
export const exportReport = (params: Query & { view: 'summary' | 'detail' }): Promise<Blob> => request.download({ url: '/order/social-reward/export', params })
