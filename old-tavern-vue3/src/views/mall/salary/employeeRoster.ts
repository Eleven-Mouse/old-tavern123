import type { WorkspaceRow } from '@/api/mall/order/payrollStatements'
import type { AttributionSummary } from '@/api/mall/order/customerAttribution'
import type { ReportGroup } from '@/api/mall/order/reporting'

export interface Employee { id: number; nickname: string }
export interface MissingPayrollRow {
  rowKey: string; id: null; employeeId: number; employeeName: string; month: string
  status: 'UNGENERATED'; revision: 0; checked: false; openIssues: 0
  baseAmount: null; tierAmount: null; rewardAmount: null; totalAmount: null; paidAmount: null
}
export type PayrollDisplayRow = (WorkspaceRow & { rowKey: string }) | MissingPayrollRow

export const payrollEmployees = (employees: Employee[], statements: WorkspaceRow[], month: string): PayrollDisplayRow[] => {
  const groups = new Map<number, WorkspaceRow[]>()
  for (const row of statements) groups.set(row.employeeId, [...(groups.get(row.employeeId) || []), row])
  const totals = [...groups.values()].map(records => {
    const latest = [...records].sort((a, b) => b.revision - a.revision)[0]
    const amount = (key: 'baseAmount' | 'tierAmount' | 'rewardAmount' | 'totalAmount' | 'paidAmount') =>
      records.reduce((sum, row) => sum + Math.round(Number(row[key]) * 100), 0) / 100
    return { ...latest, baseAmount: amount('baseAmount'), tierAmount: amount('tierAmount'),
      rewardAmount: amount('rewardAmount'), totalAmount: amount('totalAmount'), paidAmount: amount('paidAmount'),
      openIssues: records.reduce((sum, row) => sum + row.openIssues, 0) }
  })
  return payrollRoster(employees, totals, month)
}

export const payrollRoster = (employees: Employee[], statements: WorkspaceRow[], month: string): PayrollDisplayRow[] => {
  const existing = new Set(statements.map(row => row.employeeId))
  return [
    ...statements.map(row => ({ ...row, rowKey: `statement:${row.id}` })),
    ...employees.filter(employee => !existing.has(employee.id)).map((employee): MissingPayrollRow => ({
      rowKey: `employee:${employee.id}`, id: null, employeeId: employee.id,
      employeeName: employee.nickname || `员工${employee.id}`, month, status: 'UNGENERATED', revision: 0,
      checked: false, openIssues: 0, baseAmount: null, tierAmount: null, rewardAmount: null, totalAmount: null, paidAmount: null
    }))
  ]
}

export const performanceRoster = (employees: Employee[], records: AttributionSummary[]) => {
  const names = new Map(employees.map(employee => [employee.id, employee.nickname]))
  const existing = new Set(records.map(row => row.employeeId))
  return [
    ...records.map(row => ({ ...row, employeeName: names.get(row.employeeId) || `员工${row.employeeId}`, hasPerformance: true })),
    ...employees.filter(employee => !existing.has(employee.id)).map(employee => ({
      employeeId: employee.id, employeeName: employee.nickname || `员工${employee.id}`, hasPerformance: false,
      newClients: 0, consumingMembers: 0, orderCount: 0, amount: 0, knownAmount: 0, repeatMembers: 0,
      repeatOrders: 0, repeatAmount: 0, unknownAmountOrders: 0
    }))
  ]
}

export const serviceRoster = (employees: Employee[], records: ReportGroup[]): ReportGroup[] => {
  const names = new Map(employees.map(employee => [employee.id, employee.nickname]))
  const existing = new Set(records.map(row => row.id))
  return [
    ...records.map(row => ({ ...row, name: names.get(row.id) || (row.name === String(row.id) ? `员工${row.id}` : row.name) })),
    ...employees.filter(employee => !existing.has(employee.id)).map(employee => ({
      id: employee.id, name: employee.nickname || `员工${employee.id}`, customerCount: 0, bindingEventCount: 0,
      averageAmount: null, peakHour: null, summary: { orderCount: 0, quantity: 0, cupCount: 0, unknownUnitQuantity: 0,
        missingCostLines: 0, unallocatedLines: 0, salesAmount: 0, knownSalesAmount: 0, costAmount: 0, grossProfit: 0 }
    }))
  ]
}
