import request from '@/config/axios'

export interface AttributionQuery { shopId?: number; startDate?: string; endDate?: string; employeeId?: number; period: 'range' }
export interface AttributionSummary {
  employeeId: number; newClients: number; consumingMembers: number; orderCount: number
  amount: number | null; knownAmount: number; repeatMembers: number; repeatOrders: number
  repeatAmount: number | null; unknownAmountOrders: number
}
export interface AttributionSale {
  orderNo: string; employeeId: number; actualServerId?: number; memberReference: string
  businessDate: string; boundDate: string; amount: number | null; amountSource: string; repeatPurchase: boolean
}
export interface AttributionReport { shopId: number; startDate: string; endDate: string; employees: AttributionSummary[]; lines: AttributionSale[] }
export const getAttributionReport = (params: AttributionQuery) => request.get<AttributionReport>({ url: '/order/customer-attribution/report', params })
export const exportAttributionReport = (params: AttributionQuery & { view: 'summary' | 'detail' }) => request.download({ url: '/order/customer-attribution/export', params })
export interface MemberPerformance { operationId: number; sourceOperationId: number; memberId: number; employeeId: number; employeeName: string; amount: number; businessDate: string; sourceDate: string }
export const getMemberPerformance = (params: AttributionQuery) => request.get<MemberPerformance[]>({ url: '/order/member-performance', params })
export const getMemberOwner = (memberId: number) => request.get<{ bound: boolean; employeeName?: string }>({ url: '/order/member-performance/owner', params: { memberId } })
