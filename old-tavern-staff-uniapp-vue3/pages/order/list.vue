<template>
  <view class="staff-page table-tasks">
    <view class="list-header">
      <view><text class="staff-kicker">TABLE SERVICE</text><text class="staff-heading">桌台任务</text></view>
      <button class="staff-plain" :disabled="loading" :loading="loading" @tap="manualRefresh">刷新</button>
    </view>
    <text class="staff-caption list-description">与桌台总览按同一口径统计；待服务包含已下单、制作中、已出品的桌台。</text>
    <text class="staff-caption sync-message" :class="{ 'staff-notice': syncState.stale }">{{ syncText }}</text>
    <text v-if="permissionError" class="staff-notice">{{ permissionError }}</text>
    <view class="tabs">
      <button v-for="tab in tabs" :key="tab.key" :class="{ active: view === tab.key }" @tap="view = tab.key">
        {{ tab.label }} {{ hasSnapshot ? tab.count : '—' }}
      </button>
    </view>
    <view class="list-context"><text>按桌统计，同一桌只计一次；并桌源桌不重复计数。</text><text>{{ hasSnapshot ? visibleTables.length : '—' }} 桌</text></view>
    <view v-for="table in visibleTables" :key="table.tableId" :data-order-timing-table="table.tableId" class="task-card staff-card">
      <view class="table-top"><text class="table-code">{{ table.tableCode }}</text><text class="staff-badge">{{ stateText(table.status) }}</text></view>
      <text class="staff-caption">{{ table.areaName || '未分区' }}</text>
      <button class="staff-secondary task-action" :disabled="syncState.stale || (table.status === 6 && !permissions.tableOp)" @tap="openTask(table)">
        {{ table.status === 6 ? permissions.tableOp ? '前往清台' : '暂无清台权限' : '查看桌台订单' }} →
      </button>
    </view>
    <view v-if="!visibleTables.length" class="staff-card staff-empty">{{
      !hasSnapshot ? '桌台数据尚未取得，请刷新重试。' : `当前没有${tabs.find(tab => tab.key === view).label}桌台。`
    }}</view>
    <StaffNav active="orders" />
  </view>
</template>

<script setup>
import StaffNav from '@/components/StaffNav.vue'
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload, onPullDownRefresh } from '@dcloudio/uni-app'
import { staffTableList, staffOrderPermissions, staffSecureWebSocketUrl } from '@/api/staff'
import { createStaffSync } from '@/utils/staff-sync'
import { tableWorkTabs, matchesWorkFilter } from '@/utils/table-work'

const view = ref('SERVICE'), tables = ref([]), hasSnapshot = ref(false), loading = ref(false)
const permissions = ref({ tableOp: false }), permissionError = ref('')
const syncState = ref({ stale: true, connected: false, error: '' })
let pageVisible = false
const tabs = computed(() => tableWorkTabs.map(tab => ({
  ...tab, count: tables.value.filter(table => matchesWorkFilter(table, tab.key)).length
})))
const visibleTables = computed(() => tables.value.filter(table => matchesWorkFilter(table, view.value)))
const syncText = computed(() => syncState.value.error || (syncState.value.stale
  ? '桌台数据待更新，请刷新后操作' : syncState.value.connected ? '桌台任务实时更新' : '桌台任务自动更新中'))
const stateText = status => ({ 2: '已下单', 3: '制作中', 4: '已出品', 5: '待结账', 6: '待清台' })[status] || '未知'
const loadTables = async ({ isCurrent }) => {
  const [snapshot, permission] = await Promise.allSettled([staffTableList(), staffOrderPermissions()])
  if (!isCurrent()) return
  permissions.value = permission.status === 'fulfilled' ? permission.value : { tableOp: false }
  permissionError.value = permission.status === 'fulfilled' ? '' : '权限读取失败，清台入口已暂停，请刷新重试。'
  if (snapshot.status === 'rejected') throw snapshot.reason
  tables.value = snapshot.value || []
  hasSnapshot.value = true
  return { tables: tables.value }
}
const applyOrderDelta = (message) => {
  if (message.type !== 'order-sync') return false
  try {
    const delta = typeof message.content === 'string' ? JSON.parse(message.content) : message.content
    if (delta?.sync !== 'delta' || !delta.tableId || !delta.orderId) return false
    const table = tables.value.find(value => String(value.tableId) === String(delta.tableId))
    if (!table) return false
    table.currentOrderId = delta.orderId
    const state = Number(delta.orderState)
    if (table.status !== 6) table.status = state >= 60 ? 5 : state >= 40 ? 4 : state >= 30 ? 3 : 2
    hasSnapshot.value = true
    return true
  } catch { return false }
}
const sync = createStaffSync({
  url: staffSecureWebSocketUrl,
  load: loadTables,
  onState: value => { syncState.value = value },
  onMessage: applyOrderDelta,
  onIdentityChange: () => {
    tables.value = []
    hasSnapshot.value = false
    permissions.value = { tableOp: false }
    permissionError.value = ''
  }
})
const manualRefresh = async () => {
  if (loading.value) return
  loading.value = true
  const credential = uni.getStorageSync('staffAccessToken')
  try {
    await sync.refresh()
    if (pageVisible && credential === uni.getStorageSync('staffAccessToken'))
      uni.showToast({ title: syncState.value.error || permissionError.value || '已更新', icon: 'none' })
  } finally {
    loading.value = false
    uni.stopPullDownRefresh()
  }
}
const openTask = table => {
  if (syncState.value.stale) return uni.showToast({ title: '请先刷新桌台数据', icon: 'none' })
  const current = tables.value.find(item => item.tableId === table.tableId)
  if (!current || !matchesWorkFilter(current, view.value)) return
  if (current.status === 6) {
    if (!permissions.value.tableOp) return uni.showToast({ title: '暂无清台权限', icon: 'none' })
    return uni.navigateTo({ url: `/pages/order/table-op?tableId=${current.tableId}&tableCode=${encodeURIComponent(current.tableCode || '')}&action=clear` })
  }
  if (!current.currentOrderId) return uni.showToast({ title: '该桌暂无进行中订单，请刷新核对', icon: 'none' })
  uni.navigateTo({ url: `/pages/order/detail?tableId=${current.tableId}&tableCode=${encodeURIComponent(current.tableCode || '')}` })
}
onLoad(option => {
  if (tableWorkTabs.some(tab => tab.key === option.view)) view.value = option.view
})
onShow(() => { pageVisible = true; sync.start() })
onPullDownRefresh(manualRefresh)
const stop = () => { pageVisible = false; sync.stop(); uni.stopPullDownRefresh() }
onHide(stop)
onUnload(stop)
</script>

<style lang="scss" scoped>
.list-header,
.table-top,
.list-context {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20rpx;
}
.list-description,
.sync-message {
  display: block;
  margin: 12rpx 0 28rpx;
}
.tabs {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8rpx;
  padding: 8rpx;
  border-radius: 20rpx;
  background: var(--gothic-border-light);
}
.tabs button {
  min-height: max(84rpx, 44px);
  padding: 0 8rpx;
  border-radius: 14rpx;
  color: var(--gothic-text-secondary);
  background: transparent;
  font-size: 26rpx;
}
.tabs .active {
  color: var(--staff-primary);
  background: var(--gothic-card-bg);
  font-weight: 600;
  box-shadow: var(--staff-shadow);
}
.list-context {
  align-items: flex-start;
  margin: 22rpx 0;
  color: var(--gothic-text-secondary);
  font-size: 21rpx;
  line-height: 1.6;
}
.list-context > text:last-child {
  flex-shrink: 0;
}
.task-card {
  margin: 20rpx 0;
  padding: 24rpx 26rpx;
}
.table-code {
  font-size: 36rpx;
  font-weight: 700;
}
.task-action {
  width: 100%;
  margin-top: 24rpx;
}
</style>
