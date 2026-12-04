import { createOfflineQueue } from './offline-queue-core'
import { offlineSubmit, offlineSubmitV2, offlineResult, offlineCancel } from '@/api/offline-order'

const KEY = 'staffOfflineOrdersV1'
export const queue = createOfflineQueue({
  read: () => uni.getStorageSync(KEY) || [],
  write: value => uni.setStorageSync(KEY, value),
  identity: () => ({ token: uni.getStorageSync('staffAccessToken'), staffId: uni.getStorageSync('staffUserId') }),
  send: data => data.orderModel === 2 ? offlineSubmitV2(data) : offlineSubmit(data), query: offlineResult, cancel: offlineCancel,
  changed: () => uni.$emit('staff-offline-changed')
})
export const queueLabels = { SAVED: '已保存本机，尚未送达吧台', SENDING: '提交中，请勿重复操作',
  UNKNOWN: '正在核实，请勿重复下单', DELIVERED: '已送达门店', BLOCKED: '需要处理', CANCELLED: '服务端已确认取消草稿' }
let timer
let listening = false
const network = ({ isConnected }) => { uni.$emit('staff-network', isConnected); if (isConnected) void queue.flush() }
export function resumeQueue() {
  if (!listening) { uni.onNetworkStatusChange(network); listening = true }
  if (!timer) timer = setInterval(() => { void queue.flush() }, 15000)
  void queue.flush()
}
export function pauseQueue() {
  if (timer) clearInterval(timer)
  timer = null
  if (listening) uni.offNetworkStatusChange(network)
  listening = false
}
