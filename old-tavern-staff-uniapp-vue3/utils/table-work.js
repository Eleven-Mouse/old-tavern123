export const tableWorkTabs = [
  { key: 'SERVICE', label: '待服务' },
  { key: 'SETTLE', label: '待结账' },
  { key: 'CLEAR', label: '待清台' }
]

export const matchesWorkFilter = (table, key) => !table.mergedIntoTableCode && !table.mergedIntoTableId &&
  (key === 'SERVICE' ? [2, 3, 4].includes(table.status)
    : key === 'SETTLE' ? table.status === 5 : key === 'CLEAR' && table.status === 6)
