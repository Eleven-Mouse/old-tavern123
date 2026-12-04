export const productionStorageKey = (environment: string, employee: number | undefined, kind: 'item' | 'confirm' | 'bulk') =>
  `tablet-production:${encodeURIComponent(environment)}:${employee}:${kind}`

// 旧版记录没有后端环境标识，不能静默迁移后在另一个环境重发。
export function restoreProductionRequest<T>(key: string, legacyKey?: string): T | undefined {
  const saved = localStorage.getItem(key)
  if (!saved && legacyKey && sessionStorage.getItem(legacyKey)) {
    throw new Error('检测到旧版待核实请求，请先由管理员核对原环境和结果，原记录已保留')
  }
  if (!saved) return undefined
  const value = JSON.parse(saved)
  if (!value || typeof value !== 'object' || !value.data || typeof value.data.requestId !== 'string'
      || (!Number.isSafeInteger(value.orderId) && !Number.isSafeInteger(value.tableId))) {
    throw new Error('待核实请求记录异常，请联系管理员核对')
  }
  return value as T
}
