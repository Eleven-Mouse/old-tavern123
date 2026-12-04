import request from '@/config/axios'

export interface WorkShift {
  id: number
  employeeId: number
  startTime: string
  endTime?: string
  hourlyRate: number
  version: number
  attendanceId?: number
}
export const active = () => request.get<WorkShift[]>({ url: '/order/work-shifts/active' })
export const start = (data: { employeeId: number; requestId: string }) =>
  request.post<WorkShift>({ url: '/order/work-shifts/start', data })
export const finish = (id: number, expectedVersion: number) =>
  request.post<WorkShift>({ url: `/order/work-shifts/${id}/finish`, data: { expectedVersion } })
