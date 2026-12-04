import type { WorkspaceRow, Entry } from '@/api/mall/order/payrollStatements'
import type { MissingPayrollRow } from './employeeRoster'

export const cents = (amount: number) => {
  if (amount == null || !Number.isFinite(Number(amount))) throw new Error('工资金额缺失')
  return Math.round(Number(amount) * 100)
}
export const money = (amount: number) =>
  `¥${(cents(amount) / 100).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
export const checked = (entries: Entry[]) => {
  const latest = (actions: string[]) =>
    Math.max(0, ...entries.filter((e) => actions.includes(e.action)).map((e) => e.id))
  return latest(['CHECKED']) > latest(['GENERATE', 'SUBMIT', 'ISSUE'])
}
export const stage = (row: Pick<WorkspaceRow, 'status' | 'checked'> | MissingPayrollRow) =>
  row.status === 'UNGENERATED' ? 'uncreated' : row.status === 'DRAFT'
    ? 'draft'
    : row.status === 'FROZEN'
      ? 'frozen'
      : row.checked
        ? 'approve'
        : 'check'
export const paymentState = (row: Pick<WorkspaceRow, 'status' | 'totalAmount' | 'paidAmount'> | MissingPayrollRow) => {
  if (row.status === 'UNGENERATED') return 'uncreated'
  if (row.status !== 'FROZEN') return 'unfrozen'
  const total = cents(row.totalAmount),
    paid = cents(row.paidAmount)
  if (total < 0 || paid > total) return 'review'
  if (total === 0) return 'none'
  return paid === total ? 'paid' : paid > 0 ? 'partial' : 'unpaid'
}
export const summarize = (rows: WorkspaceRow[]) => {
  let total = 0,
    paid = 0
  const balances = new Map<string, number>()
  for (const row of rows.filter((r) => r.status === 'FROZEN')) {
    total += cents(row.totalAmount)
    paid += cents(row.paidAmount)
    const key = `${row.employeeId}:${row.month}`
    balances.set(key, (balances.get(key) || 0) + cents(row.totalAmount) - cents(row.paidAmount))
  }
  return {
    total: total / 100,
    paid: paid / 100,
    remaining: [...balances.values()].reduce((sum, value) => sum + Math.max(0, value), 0) / 100,
    overpaid: [...balances.values()].filter((v) => v < 0).length,
    pending: rows.filter((r) => r.status !== 'FROZEN' || r.openIssues > 0).length
  }
}
