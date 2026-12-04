import dayjs from 'dayjs'
import type { TabletItem, TabletOrder, TabletTable, TabletVoucher } from '@/api/mall/store/tablet'

// 出品屏（桌台视图 / 订单流水视图）共用的展示纯函数与文案映射。

export const orderStates: Record<number, string> = {
  10: '历史待核对',
  20: '待制作',
  30: '制作中',
  40: '已出品',
  50: '已上桌',
  60: '待结账'
}

export const platforms: Record<string, string> = {
  douyin: '抖音',
  dianping: '大众点评',
  meituan: '美团',
  other: '其他平台'
}

export const pending = (item: TabletItem) =>
  Math.max(0, item.number - (item.making || 0) - (item.ready || 0))

export const orderPendingCups = (order: TabletOrder) =>
  order.items.reduce((count, item) => count + (item.batchState === 10 ? 0 : Math.max(0, item.number - (item.ready || 0))), 0)

export const pendingCups = (table: TabletTable) =>
  table.orders.reduce((sum, order) => sum + orderPendingCups(order), 0)

export const isTimeout = (order: TabletOrder, serverNow: number, timeoutMinutes: number) =>
  [20, 30].includes(order.orderState) &&
  (order.timeout || serverNow >= dayjs(order.createTime).valueOf() + timeoutMinutes * 60000)

export const elapsedText = (order: TabletOrder, serverNow: number) => {
  const minutes = Math.max(0, Math.floor((serverNow - dayjs(order.createTime).valueOf()) / 60000))
  return minutes >= 60 ? `${Math.floor(minutes / 60)} 小时 ${minutes % 60} 分` : `${minutes} 分钟`
}

export const displayTime = (value: string) => dayjs(value).format('MM-DD HH:mm:ss')

export const safeImage = (value?: string) =>
  !!value && (/^https?:\/\//.test(value) || (value.startsWith('/') && !value.startsWith('//')))

export const validImages = (values?: string[]) => (values || []).filter(safeImage)

export const steps = (item: TabletItem) => {
  const texts = (item.processSteps || '')
    .split(/\r?\n/)
    .map((text) => text.trim())
    .filter(Boolean)
  const images = validImages(item.processImages)
  return Array.from({ length: Math.max(texts.length, images.length) }, (_, index) => ({
    text: texts[index],
    image: images[index]
  }))
}

export const voucherText = (voucher: TabletVoucher) =>
  voucher.action === 3
    ? '已撤销'
    : voucher.action === 5 || voucher.verifyStatus !== 1
      ? '待平台核对，未确认核销'
      : '已验证核销'
