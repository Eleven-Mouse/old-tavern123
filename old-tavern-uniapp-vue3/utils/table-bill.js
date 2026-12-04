const stateLabel = state => ({ 10: '历史待核对', 20: '待制作', 30: '制作中', 40: '已出品', 50: '已上桌', 60: '已上桌', 70: '已上桌' }[state] || '处理中')

// 仅合并展示，保留原始批次；付款金额始终使用服务端账单。
export function groupBillItems(orders = []) {
  const groups = new Map()
  for (const order of orders) {
    for (const item of order.items || []) {
      if (item.number <= 0) continue
      const key = JSON.stringify([item.title, item.spec, item.unitPrice, item.image, item.remark, order.remark])
      if (!groups.has(key)) groups.set(key, { ...item, key, number: 0, cents: 0, states: {}, batches: [] })
      const group = groups.get(key)
      group.number += item.number
      group.cents += Math.round(Number(item.lineAmount) * 100)
      const label = stateLabel(order.state)
      group.states[label] = (group.states[label] || 0) + item.number
      group.batches.push({ orderNo: order.orderNo, itemId: item.id, number: item.number })
    }
  }
  return [...groups.values()].map(group => ({ ...group, lineAmount: (group.cents / 100).toFixed(2),
    progress: Object.entries(group.states).map(([label, count]) => `${label} ${count}`).join(' · ') }))
}
