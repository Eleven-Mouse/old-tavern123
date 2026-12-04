import request from '@/config/axios'

export interface Statement {
  id: number
  employeeId: number
  employeeName: string
  month: string
  revision: number
  status: 'DRAFT' | 'REVIEW' | 'FROZEN'
  version: number
  snapshot: string
  baseAmount: number
  tierAmount: number
  rewardAmount: number
  totalAmount: number
}
export interface Entry {
  id: number
  action: string
  operatorId: number
  reason: string
  amount?: number
  paidDate?: string
  reference?: string
  reversedEntryId?: number
  createTime: string
}
export interface Detail {
  statement: Statement
  entries: Entry[]
  paidAmount: number
  periodOutstanding: number
  openIssues: number
}
export interface Profile {
  id?: number
  employeeId: number
  effectiveFrom: string
  hourlyPay: boolean
  cupBonus: boolean
  reason: string
}
export type WorkspaceRow = Omit<Statement, 'snapshot'> & {
  paidAmount: number
  openIssues: number
  checked: boolean
}
const prefix = '/order/payroll-statements'
export const exportStatements = (params: { month: string; employeeId?: number }) =>
  request.download({ url: `${prefix}/export`, params })
export const workspace = async (month?: string): Promise<WorkspaceRow[]> => {
  const rows = await request.get<
    {
      statement: Omit<Statement, 'snapshot'>
      paidAmount: number
      openIssues: number
      checked: boolean
    }[]
  >({ url: `${prefix}/workspace`, params: { month } })
  return rows.map(({ statement, ...progress }) => ({ ...statement, ...progress }))
}
export const list = (employeeId?: number) =>
  request.get<Statement[]>({ url: prefix, params: { employeeId } })
export const detail = (id: number) => request.get<Detail>({ url: `${prefix}/${id}` })
export const generate = (data: { employeeId: number; month: string }) =>
  request.post<Statement>({ url: prefix, data })
export const profiles = () => request.get<Profile[]>({ url: `${prefix}/profiles` })
export const addProfile = (data: Profile) => request.post({ url: `${prefix}/profiles`, data })
export const action = (id: number, action: string, version: number, reason: string) =>
  request.post({ url: `${prefix}/${id}/${action}`, data: { version, reason } })
export const pay = (
  id: number,
  data: { requestId: string; amount: number; paidDate: string; reference: string; reason: string }
) => request.post({ url: `${prefix}/${id}/payments`, data })
export const reverse = (id: number, entryId: number, data: { requestId: string; reason: string }) =>
  request.post({ url: `${prefix}/${id}/payments/${entryId}/reverse`, data })
export const resolvePaymentRequest = (id: number, data: { requestId: string; reason: string }) =>
  request.post<'PAY' | 'CANCEL_PAY'>({ url: `${prefix}/${id}/payments/resolve-request`, data })
