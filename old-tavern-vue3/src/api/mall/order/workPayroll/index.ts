import request from '@/config/axios'
import type { ReportQuery } from '../reporting'

export interface Attendance {
  id?: number
  shopId: number
  employeeId: number
  startTime: string
  endTime: string
  hourlyRate?: number
  status?: number
  version?: number
  expectedVersion?: number
  reason: string
}
export interface HourlyRate { id?: number; shopId: number; employeeId: number; effectiveFrom: string; hourlyRate: number }
export interface PayrollRow {
  month: string; statDate?: string; makerId: number; workDays: number; workedHours: number
  cupCount: number; knownBaseAmount: number; baseAmount: number | null; tierAmount: number
  totalAmount: number | null; pendingRecords: number; missingAttendanceDays: number
}
export interface PayrollReport {
  shopId: number; startDate: string; endDate: string; enabled: boolean; effectiveFrom?: string
  daily: PayrollRow[]; monthly: PayrollRow[]; unknownUnitQuantity: number; legacyQuantity: number
}
export interface AttendanceAudit { id: number; operatorId: number; action: string; reason: string; beforeData?: string; afterData: string }
export const getPayrollReport = (params: ReportQuery) => request.get<PayrollReport>({ url: '/order/work-payroll/report', params })
export const exportPayrollReport = (params: ReportQuery & { view: 'daily' | 'monthly' }) => request.download({ url: '/order/work-payroll/export', params })
export const activate = (shopId: number) => request.post({ url: '/order/work-payroll/activate', params: { shopId } })
export const getRates = (shopId: number) => request.get<HourlyRate[]>({ url: '/order/work-payroll/rates', params: { shopId } })
export const addRate = (data: HourlyRate) => request.post({ url: '/order/work-payroll/rates', data })
export const getAttendance = (params: ReportQuery) => request.get<Attendance[]>({ url: '/order/work-payroll/attendance', params })
export const saveAttendance = (data: Attendance) => request.post({ url: '/order/work-payroll/attendance', data })
export const confirmAttendance = (id: number, data: { shopId: number; expectedVersion: number }) => request.post({ url: `/order/work-payroll/attendance/${id}/confirm`, data })
export const getHistory = (id: number, shopId: number) => request.get<AttendanceAudit[]>({ url: `/order/work-payroll/attendance/${id}/history`, params: { shopId } })
