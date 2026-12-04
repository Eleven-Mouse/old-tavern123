<template>
  <view class="staff-page">
    <view class="workbench-header">
      <image class="staff-emblem" src="/static/tavern/crest.png" />
      <view
        ><text class="staff-kicker">OLD TAVERN · 门店服务</text
        ><text class="staff-heading">服务工作台</text></view
      >
      <button class="refresh-button staff-plain" :loading="loading" :disabled="loading" @tap="manualRefresh">刷新</button>
    </view>
    <view class="connection" :class="{ 'connection--stale': syncState.stale }">
      <view class="connection-dot" /><text>{{ syncText }}</text
      ><text v-if="syncState.lastUpdated && !syncState.stale" class="connection-time"
        >{{ displayTime(syncState.lastUpdated) }} 更新</text
      >
    </view>
    <text v-if="permissionError" class="staff-notice">{{ permissionError }}</text>
    <view v-if="paymentTasks.length || paymentError" class="calls-card staff-card">
      <text v-if="paymentError" class="staff-notice">{{ paymentError }}</text>
      <view class="calls-heading"
        ><view
          ><text class="staff-section-title">结账呼叫</text
          ><text class="call-count">{{ paymentTasks.length }}</text></view
        ><button class="staff-plain" @tap="showAllCalls = !showAllCalls">
          {{ showAllCalls ? '收起' : '查看全部' }}
        </button></view
      >
      <view
        v-for="task in showAllCalls ? paymentTasks : paymentTasks.slice(0, 2)"
        :key="task.id"
        class="call-item"
      >
        <view class="call-info"
          ><text class="call-title"
            >{{ task.tableCode }}
            <text class="staff-caption">{{
              task.claimedByMe ? '我已接待' : task.claimed ? '同事已接待' : '待接待'
            }}</text></text
          ><text class="staff-caption"
            >应付 ¥{{ Number(task.payableAmount).toFixed(2) }} ·
            {{ displayTime(task.triggerTime) }}</text
          ></view
        >
        <button
          v-if="permissions.operate && !task.claimed"
          class="staff-primary"
          :disabled="!!claimingId || syncState.stale"
          @tap="claimTask(task)"
        >
          接待
        </button>
        <button v-else class="staff-secondary" @tap="openTask(task)">
          去结账
        </button>
        <button
          v-if="!task.claimed"
          class="staff-plain"
          @tap="openTask(task)"
        >
          详情
        </button>
      </view>
      <text class="staff-caption">接待后仍需核对商户实际到账，再确认结账。</text>
    </view>
    <button class="staff-secondary" @tap="openPending">{{ offlineOnline ? '网络已连接' : '当前离线' }} · 待提交 {{ pendingCount }} 笔</button>
    <view class="quick-actions">
      <button
        class="staff-primary create-action"
        :disabled="!permissions.create"
        @tap="openCreate"
      >
        <image class="staff-tool-icon" src="/static/tavern/goblet.png" />
        <view
          ><text class="quick-title">代客下单</text
          ><text class="quick-description">选桌、选饮品，快速送单</text></view
        ><text>→</text>
      </button>
      <view class="tools">
        <button class="staff-card tool" @tap="openVoucher">
          <image class="staff-tool-icon" src="/static/tavern/crest.png" /><text>验券登记</text>
        </button>
        <button class="staff-card tool" @tap="openMember">
          <image class="staff-tool-icon" src="/static/tavern/rose.png" /><text>识别会员</text>
        </button>
        <button class="staff-card tool" @tap="openSocialReward">
          <image class="staff-tool-icon" src="/static/tavern/candle.png" /><text>社媒奖励</text>
        </button>
        <button class="staff-card tool" @tap="openPayroll">
          <image class="staff-tool-icon" src="/static/tavern/goblet.png" /><text>我的业绩与薪酬</text>
        </button>
      </view>
    </view>
    <view id="table-overview" class="staff-section-head"
      ><text class="staff-section-title"
        >桌台总览 <text class="table-total">{{ tables.length }} 桌</text></text
      ><text class="staff-caption">{{ emptyCount }} 桌空闲</text></view
    >
    <text class="staff-caption table-hint">点按桌卡查看订单；桌台操作可换桌、并桌、分桌或清台。</text>
    <view class="table-controls">
      <input
        v-model.trim="tableKeyword"
        class="staff-input"
        placeholder="搜索桌号，如 A01"
        confirm-type="search"
      />
      <scroll-view scroll-x class="filter-scroll"
        ><view class="filter-row"
          ><button
            v-for="filter in tableFilters"
            :key="filter.key"
            class="filter-chip"
            :class="{ 'filter-chip--active': tableFilter === filter.key }"
            @tap="tableFilter = filter.key"
          >
            {{ filter.label }} <text>{{ hasTableSnapshot ? filter.value : '—' }}</text>
          </button></view
        ></scroll-view
      >
      <scroll-view v-if="areas.length > 1" scroll-x class="filter-scroll"
        ><view class="area-row"
          ><button
            class="area-chip"
            :class="{ 'area-chip--active': activeArea === '' }"
            @tap="activeArea = ''"
          >
            全部区域</button
          ><button
            v-for="area in areas"
            :key="area"
            class="area-chip"
            :class="{ 'area-chip--active': activeArea === area }"
            @tap="activeArea = area"
          >
            {{ area }}
          </button></view
        ></scroll-view
      >
    </view>
    <view class="table-grid">
      <view
        v-for="table in visibleTables"
        :data-order-timing-table="table.tableId"
        :key="table.tableId"
        class="table"
        :class="`table--${table.status}`"
        @tap="openTable(table)"
        @longpress="tableActions(table)"
      >
        <view class="table-top"
          ><text class="table-code">{{ table.tableCode }}</text
          ><text class="table-state">{{ stateText(table.status) }}</text></view
        >
        <text class="table-area">{{ table.areaName || '未分区' }}</text>
        <text v-if="table.mergedIntoTableCode" class="table-merged">已并入 {{ table.mergedIntoTableCode }}</text>
        <view class="table-bottom"
          ><text>{{
            table.currentOrderId ? '查看订单' : table.status === 6 ? '已结账，待清台' : permissions.create ? '点击下单' : '暂无订单'
          }}</text
          ><text>↗</text></view
        >
        <button v-if="permissions.tableOp" class="staff-secondary table-operation" @tap.stop="openTableOperation(table)">桌台操作</button>
      </view>
    </view>
    <view v-if="!loading && !visibleTables.length" class="staff-empty">{{
      !hasTableSnapshot ? '桌台数据尚未取得，请刷新重试。' : tables.length ? `当前没有符合条件的${tableFilters.find(item => item.key === tableFilter)?.label || ''}桌台。` : '暂无桌台，请联系管理员配置。'
    }}</view>
    <view class="staff-section-head"
      ><text class="staff-section-title">桌台工作概览</text
      ><text class="staff-caption">按桌统计</text></view
    >
    <view class="personal-summary staff-card"
      ><button
        v-for="item in workbenchCards"
        :key="item.label"
        class="summary-card"
        @tap="selectWorkTables(item.key)"
      >
        <text class="summary-value">{{ hasTableSnapshot ? item.value : '—' }}</text
        ><text class="staff-caption">{{ item.label }} ›</text>
      </button></view
    >
    <text class="summary-note staff-caption">待服务包含已下单、制作中、已出品的桌台；同一桌只计一次。</text>
    <view v-if="expiryReminders.length" class="expiry-card staff-card">
      <view class="calls-heading"
        ><text class="staff-section-title">权益到期提醒 · {{ expiryReminders.length }}</text
        ><button class="staff-plain" @tap="showAllExpiries = !showAllExpiries">
          {{ showAllExpiries ? '收起' : '展开' }}
        </button></view
      >
      <template v-if="showAllExpiries"
        ><view v-for="gift in expiryReminders" :key="`${gift.kind}-${gift.id}`" class="expiry-item"
          ><text
            >会员 #{{ gift.memberId }} · {{ gift.kind === 'COUPON' ? '优惠券' : gift.kind === 'QUALIFICATION' ? '会员资格' : gift.kind === 'DRINK' ? '赠饮' : '促销权益' }} {{ ['GIFT','COUPON'].includes(gift.kind) ? '¥' + gift.remainAmount : '' }}</text
          ><text class="staff-caption"
            >{{ gift.days === 0 ? '今天到期' : `${gift.days} 天后到期` }} · {{ gift.reason }}</text
          ></view
        ></template
      >
      <text v-else class="staff-caption">展开查看即将到期的会员权益。</text>
    </view>
    <StaffNav active="tables" />
  </view>
</template>

<script setup>
import { queue } from '@/utils/offline-queue'
const pendingCount = ref(0), offlineOnline = ref(true)
const updatePending = () => { pendingCount.value = queue.list().filter(e => !['DELIVERED', 'CANCELLED'].includes(e.state)).length }
const updateNetwork = value => { offlineOnline.value = value }
const openPending = () => uni.navigateTo({ url: '/pages/order/pending' })
import StaffNav from '@/components/StaffNav.vue'

import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import {
  staffCouponExpiryReminders,
  staffExpiryReminders,
  staffOperationReminders,
  staffTableList,
  staffSecureWebSocketUrl,
  staffOrderPermissions,
  staffPaymentAssistance,
  staffClaimPaymentAssistance
} from '@/api/staff'
import { createStaffSync } from '@/utils/staff-sync'
import { tableWorkTabs, matchesWorkFilter } from '@/utils/table-work'
const openSocialReward = () => uni.navigateTo({ url: '/pages/social-reward/index' })
const openPayroll = () => uni.navigateTo({ url: '/pages/payroll/index' })
const permissions = ref({ create: false, operate: false })
const tables = ref([])
const loading = ref(false)
const hasTableSnapshot = ref(false)
const permissionError = ref(''), paymentError = ref('')
const expiryReminders = ref([])
const showAllExpiries = ref(false)
const paymentTasks = ref([])
const claimingId = ref(null)
const syncState = ref({ connected: false, syncing: false, stale: true, lastUpdated: 0, error: '' })
const syncText = computed(
  () =>
    syncState.value.error ||
    (syncState.value.stale
        ? '信息待更新，请刷新后操作'
        : syncState.value.connected
          ? '桌台状态实时更新'
          : '自动更新中')
)
const displayTime = (value) =>
  typeof value === 'number'
    ? new Date(value).toLocaleTimeString()
    : String(value || '').replace('T', ' ')
let pageVisible = false,
  expiryGeneration = 0
let expiryPrompted = false
const emptyCount = computed(() => tables.value.filter((item) => item.status === 0).length)
const workbenchCards = computed(() => tableWorkTabs.map(item => ({
  ...item, value: tables.value.filter(table => matchesWorkFilter(table, item.key)).length
})))
const tableKeyword = ref(''),
  tableFilter = ref('ALL'),
  activeArea = ref(''),
  showAllCalls = ref(false)
const areas = computed(() => [...new Set(tables.value.map((table) => table.areaName || '未分区'))])
const tableFilters = computed(() => [
  { key: 'ALL', label: '全部', value: tables.value.length },
  { key: 'IDLE', label: '空台', value: emptyCount.value },
  ...workbenchCards.value
])
const visibleTables = computed(() =>
  tables.value.filter(
    (table) =>
      (!tableKeyword.value ||
        String(table.tableCode).toLowerCase().includes(tableKeyword.value.toLowerCase())) &&
      (!activeArea.value || (table.areaName || '未分区') === activeArea.value) &&
      (tableFilter.value === 'ALL' ||
        (tableFilter.value === 'IDLE' && table.status === 0) ||
        (['SERVICE', 'SETTLE', 'CLEAR'].includes(tableFilter.value) && matchesWorkFilter(table, tableFilter.value)))
  )
)
const selectWorkTables = (key) => {
  tableKeyword.value = ''
  activeArea.value = ''
  tableFilter.value = key
  uni.pageScrollTo({ selector: '#table-overview', duration: 200 })
}
const states = {
  0: '空台',
  1: '已开台',
  2: '已下单',
  3: '制作中',
  4: '已出品',
  5: '待结账',
  6: '已结账'
}
const stateText = (state) => states[state] || '未知'
const loadTables = async ({ isCurrent }) => {
  const [tableData, permissionData, tasks] = await Promise.allSettled([
    staffTableList(),
    staffOrderPermissions(),
    staffPaymentAssistance()
  ])
  if (!isCurrent()) return
  permissions.value = permissionData.status === 'fulfilled' ? permissionData.value : { create: false, operate: false }
  permissionError.value = permissionData.status === 'fulfilled' ? '' : '权限读取失败，操作已暂停，请刷新重试。'
  paymentError.value = tasks.status === 'fulfilled' ? '' : '结账呼叫更新失败，保留上次记录，请刷新核对。'
  if (tasks.status === 'fulfilled') paymentTasks.value = tasks.value || []
  if (tableData.status === 'rejected') throw tableData.reason
  tables.value = tableData.value || []
  hasTableSnapshot.value = true
  try {
    const owner = uni.getStorageSync?.('staffUserId')
    if (owner) {
      uni.setStorageSync?.(`staff-create-permission-${owner}`, { create: !!permissions.value.create })
      uni.setStorageSync?.(`staff-tables-${owner}`, tables.value)
    }
  } catch { /* 缓存失败不影响在线数据；离线选品时会明确提示。 */ }
  return { tables: tables.value }
}
const loadExpiryReminders = async (notify = false) => {
  const request = ++expiryGeneration
  const credential = uni.getStorageSync?.('staffAccessToken')
  const [gifts, coupons, operations] = await Promise.all([staffExpiryReminders(), staffCouponExpiryReminders(), staffOperationReminders()])
  if (
    request !== expiryGeneration ||
    !pageVisible ||
    credential !== uni.getStorageSync?.('staffAccessToken')
  )
    return
  expiryReminders.value = [
    ...(gifts || []).map((gift) => ({ ...gift, kind: 'GIFT' })),
    ...(coupons || []).map((coupon) => ({ ...coupon, kind: 'COUPON' })),
    ...(operations || []).map((entry) => ({ ...entry.benefit, kind: entry.kind }))
  ].sort((a, b) => a.days - b.days)
  const todayCount = expiryReminders.value.filter((gift) => gift.days === 0).length
  if (notify && todayCount && !expiryPrompted) {
    expiryPrompted = true
    uni.showModal({
      title: '会员权益到期提醒',
      content: `有 ${todayCount} 笔会员权益今天到期，请查看工作台到期列表并提醒会员。`,
      showCancel: false
    })
  }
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
    hasTableSnapshot.value = true
    return true
  } catch { return false }
}
const sync = createStaffSync({
  url: staffSecureWebSocketUrl,
  load: loadTables,
  onState: (value) => {
    // 轮询/推送触发的静默刷新不再锁定 loading，仅手动刷新与接待操作使用按钮状态
    syncState.value = value
  },
  onIdentityChange: () => {
    tables.value = []
    hasTableSnapshot.value = false
    permissionError.value = ''
    paymentError.value = ''
    paymentTasks.value = []
    expiryReminders.value = []
    permissions.value = { create: false, operate: false }
    expiryGeneration++
  },
  onMessage: (message) => {
    if (['gift-expire', 'coupon-expire'].includes(message.type))
      loadExpiryReminders(true).catch(() => {})
    return applyOrderDelta(message)
  }
})
const refresh = () => {
  loading.value = true
  return sync.refresh().finally(() => {
    loading.value = false
    uni.stopPullDownRefresh()
  })
}
const manualRefresh = async () => {
  if (loading.value) return
  const credential = uni.getStorageSync('staffAccessToken')
  await refresh()
  if (pageVisible && credential === uni.getStorageSync('staffAccessToken'))
    uni.showToast({ title: syncState.value.error || permissionError.value || paymentError.value || '已更新', icon: 'none' })
}
const openTask = (task) =>
  uni.navigateTo({
    url: `/pages/order/detail?tableId=${task.tableId}&tableCode=${encodeURIComponent(task.tableCode)}`
  })
const claimTask = async (task) => {
  if (claimingId.value || syncState.value.stale || !permissions.value.operate) return
  claimingId.value = task.id
  try {
    await staffClaimPaymentAssistance(task.id)
    if (pageVisible) uni.showToast({ title: '已接待，请前往服务顾客', icon: 'none' })
  } catch {
    if (pageVisible) uni.showToast({ title: '接待结果未确认，请刷新核对', icon: 'none' })
  } finally {
    await refresh()
    claimingId.value = null
  }
}
const openTable = (table) => {
  // 并桌源桌：订单已挂到主桌，点按与长按一致，直接查看主桌账单
  if (table.mergedIntoTableCode)
    return uni.navigateTo({
      url: `/pages/order/detail?tableId=${table.mergedIntoTableId}&tableCode=${encodeURIComponent(table.mergedIntoTableCode)}`
    })
  // 允许在数据暂未更新时查看订单详情，详情页会自行补拉并以服务端版本校验兜底
  if (!table.currentOrderId) {
    if (table.status === 6) return openTableOperation(table)
    if (permissions.value.create)
      return uni.navigateTo({ url: `/pages/order/create?tableId=${table.tableId}` })
    return uni.showToast({ title: '该桌暂无进行中订单', icon: 'none' })
  }
  uni.navigateTo({
    url: `/pages/order/detail?tableId=${table.tableId}&tableCode=${encodeURIComponent(table.tableCode)}`
  })
}
const openTableOperation = (table) => {
  if (!permissions.value.tableOp) return uni.showToast({ title: '没有桌台操作权限', icon: 'none' })
  if (table.mergedIntoTableCode) return tableActions(table)
  uni.navigateTo({ url: `/pages/order/table-op?tableId=${table.tableId}&tableCode=${encodeURIComponent(table.tableCode)}` })
}
// 长按桌卡：换桌 / 并桌 / 分桌 / 清台入口（点按仍是查看订单 / 下单）
const tableActions = (table) => {
  if (!permissions.value.tableOp) return
  // 并桌源桌：订单已挂到主桌，仅提供查看主桌入口，结账后自动释放
  if (table.mergedIntoTableCode) {
    return uni.showActionSheet({
      itemList: [`查看主桌 ${table.mergedIntoTableCode} 账单`],
      success: () =>
        uni.navigateTo({
          url: `/pages/order/detail?tableId=${table.mergedIntoTableId}&tableCode=${encodeURIComponent(table.mergedIntoTableCode)}`
        })
    })
  }
  const base = `/pages/order/table-op?tableId=${table.tableId}&tableCode=${encodeURIComponent(table.tableCode)}`
  const options = table.currentOrderId ? ['换桌', '并桌', '分桌', '清台'] : ['清台']
  uni.showActionSheet({
    itemList: options,
    success: ({ tapIndex }) => {
      const choice = options[tapIndex]
      if (choice === '换桌') return uni.navigateTo({ url: base })
      uni.navigateTo({ url: `${base}&action=${choice === '并桌' ? 'merge' : choice === '分桌' ? 'split' : 'clear'}` })
    }
  })
}
const openMember = () => uni.navigateTo({ url: '/pages/member/find' })
const openCreate = () => uni.navigateTo({ url: '/pages/order/create' })
const openVoucher = () => uni.navigateTo({ url: '/pages/voucher/check' })
onLoad(() => sync.start())
onPullDownRefresh(manualRefresh)
onShow(() => {
  const cached = uni.getStorageSync(`staff-create-permission-${uni.getStorageSync('staffUserId')}`)
  if (cached && !permissions.value.create) permissions.value = { create: !!cached.create, operate: false }
  // 缓存优先：先渲染上次桌台列表，再由 sync 补拉最新数据，避免白屏等待
  try {
    const cachedTables = uni.getStorageSync(`staff-tables-${uni.getStorageSync('staffUserId')}`)
    if (Array.isArray(cachedTables) && !hasTableSnapshot.value) {
      tables.value = cachedTables
      hasTableSnapshot.value = true
    }
  } catch { /* 缓存不可用时直接走在线刷新 */ }
  updatePending()
  uni.$on('staff-offline-changed', updatePending)
  uni.$on('staff-network', updateNetwork)
  uni.getNetworkType({ success: r => updateNetwork(r.networkType !== 'none') })
  pageVisible = true
  sync.start()
  loadExpiryReminders(true).catch(() => {})
})
const stopSync = () => {
  pageVisible = false
  expiryGeneration++
  sync.stop()
  uni.stopPullDownRefresh()
}
const detachQueue = () => { uni.$off('staff-offline-changed', updatePending); uni.$off('staff-network', updateNetwork) }
onHide(detachQueue)
onUnload(detachQueue)
onHide(stopSync)
onUnload(stopSync)
</script>

<style lang="scss" scoped>
.workbench-header,
.calls-heading,
.table-top,
.table-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
}
.refresh-button {
  flex-shrink: 0;
}
.connection {
  display: flex;
  align-items: center;
  gap: 12rpx;
  margin: 18rpx 0 28rpx;
  color: var(--gothic-text-secondary);
  font-size: 22rpx;
  line-height: 1.5;
}
.connection-dot {
  flex-shrink: 0;
  width: 12rpx;
  height: 12rpx;
  border-radius: 50%;
  background: var(--staff-primary);
}
.connection-time {
  margin-left: auto;
  font-size: 20rpx;
}
.connection--stale {
  color: var(--gothic-warning);
  flex-wrap: wrap;
}
.connection--stale .connection-dot {
  background: var(--gothic-warning);
}
.staff-page .create-action {
  width: 100%;
  justify-content: flex-start;
  gap: 24rpx;
  min-height: 124rpx;
  padding: 24rpx 28rpx;
  border-radius: 22rpx;
}
.create-action > text:last-child {
  margin-left: auto;
}
.quick-title {
  display: block;
  font-size: 32rpx;
  font-weight: 600;
}
.quick-description {
  display: block;
  margin-top: 6rpx;
  font-size: 22rpx;
  opacity: 0.8;
}
.tools {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16rpx;
  margin-top: 16rpx;
}
.staff-page .tool {
  flex-direction: column;
  gap: 6rpx;
  min-height: 116rpx;
  padding: 16rpx 8rpx;
  color: var(--gothic-text);
  font-size: 24rpx;
}
.calls-card,
.expiry-card {
  margin-top: 24rpx;
  padding: 8rpx 24rpx 24rpx;
}
.calls-card {
  border-color: var(--gothic-gold-border-soft);
}
.calls-heading {
  min-height: max(88rpx, 44px);
}
.calls-heading > view {
  display: flex;
  align-items: center;
  gap: 12rpx;
}
.call-count {
  padding: 4rpx 12rpx;
  border-radius: 10rpx;
  background: var(--staff-warning-bg);
  color: var(--gothic-warning);
  font-size: 24rpx;
}
.call-item {
  display: flex;
  align-items: center;
  gap: 8rpx;
  padding: 18rpx 0;
  border-top: 1rpx solid var(--gothic-border-light);
}
.call-info {
  flex: 1;
  min-width: 0;
}
.call-title {
  display: block;
  font-size: 30rpx;
  font-weight: 600;
}
.call-title .staff-caption {
  display: inline;
  margin-left: 12rpx;
}
.call-item button {
  flex-shrink: 0;
  min-height: max(80rpx, 44px);
  padding: 0 18rpx;
  font-size: 24rpx;
}
.table-hint {
  display: block;
  margin: -8rpx 0 4rpx;
}
.table-total {
  color: var(--gothic-text-secondary);
  font-weight: 400;
  font-size: 24rpx;
}
.filter-scroll {
  width: 100%;
  white-space: nowrap;
}
.filter-row,
.area-row {
  display: flex;
  gap: 12rpx;
  padding: 18rpx 0 4rpx;
}
.filter-row .filter-chip {
  flex-shrink: 0;
  min-height: max(76rpx, 44px);
  padding: 0 20rpx;
  color: var(--gothic-text-secondary);
  background: var(--gothic-card-bg);
  border: 1rpx solid var(--gothic-border-light);
  font-size: 24rpx;
}
.filter-row .filter-chip--active {
  background: var(--staff-primary);
  color: var(--staff-on-primary);
  border-color: var(--staff-primary);
}
.filter-chip text {
  opacity: 0.75;
  font-size: 22rpx;
}
.area-row .area-chip {
  flex-shrink: 0;
  min-height: max(72rpx, 44px);
  color: var(--gothic-text-secondary);
  background: transparent;
  padding: 0 16rpx;
  font-size: 24rpx;
}
.area-row .area-chip--active {
  color: var(--staff-primary);
  font-weight: 700;
}
.table-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18rpx;
  margin-top: 20rpx;
}
.staff-page .table {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 0;
  min-width: 0;
  min-height: 232rpx;
  padding: 24rpx;
  border: 1rpx solid var(--gothic-border);
  border-top: 6rpx solid var(--gothic-border);
  border-radius: 20rpx;
  color: var(--gothic-text);
  background: var(--gothic-card-bg);
  text-align: left;
}
.table-top {
  align-items: flex-start;
  flex-wrap: wrap;
  gap: 8rpx;
}
.table-code {
  font-size: 36rpx;
  font-weight: 700;
  overflow-wrap: anywhere;
}
.table-state {
  font-size: 20rpx;
  padding: 7rpx 10rpx;
  border-radius: 8rpx;
  background: var(--gothic-card-sub-bg);
  color: var(--gothic-text-secondary);
}
.table-area {
  margin: 12rpx 0 24rpx;
  color: var(--gothic-text-secondary);
  font-size: 22rpx;
}
.table-merged {
  display: block;
  margin: -16rpx 0 24rpx;
  padding: 6rpx 12rpx;
  border-radius: 8rpx;
  background: var(--gothic-card-sub-bg);
  color: var(--gothic-gold);
  font-size: 20rpx;
  align-self: flex-start;
}
.table-bottom {
  margin-top: auto;
  padding-top: 14rpx;
  border-top: 1rpx solid var(--gothic-border-light);
  font-size: 22rpx;
  color: var(--staff-primary);
}
.table-operation {
  width: 100%;
  margin-top: 16rpx;
}
.staff-page .table--0 {
  border-top-color: var(--staff-primary);
}
.table--0 .table-state {
  color: var(--staff-primary);
  background: var(--staff-primary-soft);
}
.staff-page .table--3,
.staff-page .table--4 {
  border-top-color: var(--gothic-gold);
}
.staff-page .table--5 {
  border-color: var(--gothic-gold-border-soft);
  border-top-color: var(--gothic-warning);
}
.table--5 .table-state {
  color: var(--gothic-warning);
  background: var(--staff-warning-bg);
}
.personal-summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  padding: 12rpx 0;
}
.staff-page .summary-card {
  display: flex;
  flex-direction: column;
  gap: 10rpx;
  min-height: 132rpx;
  padding: 16rpx 8rpx;
  color: var(--gothic-text);
  background: transparent;
  border-radius: 0;
  border-right: 1rpx solid var(--gothic-border-light);
}
.summary-card:last-child {
  border: none;
}
.summary-value {
  font-size: 40rpx;
  font-weight: 700;
}
.summary-note {
  margin-top: 16rpx;
  font-size: 21rpx;
}
.expiry-item {
  padding: 20rpx 0;
  border-top: 1rpx solid var(--gothic-border-light);
  font-size: 26rpx;
}
@media (min-width: 600px) {
  .table-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .quick-actions {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 24rpx;
  }
  .tools {
    margin: 0;
  }
}
@media (min-width: 900px) {
  .table-grid {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}
@media (min-width: 600px) {
  .tools .tool {
    font-size: 14px;
    padding: 12px 8px;
    white-space: nowrap;
  }
  .quick-title {
    font-size: 20px;
  }
  .quick-description {
    font-size: 13px;
  }
  .staff-page .create-action {
    gap: 16px;
    text-align: left;
  }
  .staff-page .table {
    min-height: 160px;
    padding: 20px;
  }
  .table-code {
    font-size: 26px;
  }
  .table-state {
    font-size: 12px;
  }
  .table-area,
  .table-bottom {
    font-size: 14px;
  }
}
.workbench-header { padding: 12rpx 0 28rpx; border-bottom: 1rpx solid var(--gothic-border); }
.workbench-header > view { flex: 1; min-width: 0; }
.staff-page .create-action { color: var(--gothic-text); border: 1rpx solid #8b3537; background: linear-gradient(120deg, #6b1418, #390e13); border-radius: 14rpx; }
.staff-page .tool { border-radius: 12rpx; }
.staff-page .calls-card { border-top: 3rpx solid var(--gothic-gold); background: linear-gradient(135deg, #33251e, var(--gothic-card-bg)); }
.table-code { font-family: var(--staff-font-heading); letter-spacing: 2rpx; font-size: 44rpx; }
.staff-page .table { border-radius: 14rpx; }
.staff-page .table--0 { border-top-color: #799a7d; }
.table--0 .table-state { color: #b5cfb6; background: #29352a; }
.staff-page .table--2 { border-top-color: #a84a45; }
.table--2 .table-state { color: #efb3aa; background: #3d2020; }
.staff-page .table--5 { border-top-color: var(--gothic-gold); }
</style>
