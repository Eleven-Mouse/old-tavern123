<template>
  <view class="staff-page table-op">
    <view v-if="pendingOperation" class="staff-notice">上次桌台操作结果待核实，请勿重复操作。<button class="staff-secondary" :disabled="submitting" @tap="retryOperation">核实原操作</button></view>
    <view v-if="operationError" class="staff-notice">操作未完成：{{ operationError }}</view>
    <view class="op-header"
      ><view
        ><text class="staff-kicker">TABLE OPS</text
        ><text class="staff-heading">{{ tableCode || '桌台' }} <text class="header-label">桌台操作</text></text
        ><text class="staff-caption">换桌 / 并桌 / 分桌 / 清台；操作实时同步平板与工作台。</text></view
      ></view
    >
    <view class="staff-card preview-card">
      <template v-if="preview"
        ><text class="staff-section-title">当前订单 · {{ preview.orders.length }} 笔</text
        ><view v-for="order in preview.orders" :key="order.id" class="preview-order"
          ><view class="order-line"
            ><text class="staff-caption">订单 {{ order.orderId }} · {{ stateText(order.orderState) }}</text
            ><text class="staff-caption">¥{{ money(order.payPrice) }}</text></view
          ><text v-for="item in order.items" :key="item.id" class="staff-caption item-line"
            >{{ item.title }} {{ item.spec?.replace(/[,|]/g, ' / ') }} ×{{ item.number }} · 制作中 {{ item.making }} · 已出品 {{ item.ready }} · 已上桌 {{ item.served }}</text
          ></view
        ><text v-if="!preview.orders.length" class="staff-caption">该桌暂无进行中订单，无需换桌或分桌；如需释放桌台可清台。</text
        ></template
      >
      <view v-else
        ><text class="staff-caption">{{ previewError || '正在读取桌台订单…' }}</text
        ><button class="staff-secondary" :disabled="loading" @tap="loadPreview">重新读取</button></view
      >
    </view>
    <view class="op-actions">
      <button class="staff-primary" :disabled="!preview || !preview.orders.length || loading || submitting || !!pendingOperation" @tap="startChange">换桌</button>
      <button class="staff-primary" :disabled="!preview || !preview.orders.length || loading || submitting || !!pendingOperation" @tap="startMerge">并桌</button>
      <button class="staff-secondary" :disabled="!preview || preview.orders.length !== 1 || loading || submitting || !!pendingOperation" @tap="startSplit">分桌</button>
      <button class="staff-secondary" :disabled="!preview || loading || preview.orders.length > 0 || !preview.businessSessionId || preview.table.status === 0 || !!pendingOperation" @tap="startClear">清台</button>
    </view>
    <text v-if="preview?.orders.length" class="staff-caption">仍有未结订单，暂不能清台。</text>
    <text v-else-if="preview && !preview.businessSessionId" class="staff-caption">当前为空台，无需清台。</text>

    <view v-if="action === 'change'" class="op-panel"
      ><text class="staff-section-title">换到哪张桌？</text
      ><text class="staff-caption">仅列出空台；整桌订单与出品进度一起迁移，完成后原桌清空。</text
      ><picker
        :range="targetOptions"
        range-key="label"
        :value="targetIndex"
        :disabled="loading"
        @change="selectTarget"
        ><view class="op-picker">{{ targetOptions[targetIndex]?.label || '请选择目标空桌' }} ⌄</view></picker
      ><text class="field-label">换桌原因（必填）</text
      ><textarea v-model.trim="reason" :disabled="submitting" maxlength="200" placeholder="如顾客要求换位置" /><view
        class="op-actions"
        ><button class="staff-plain" :disabled="submitting" @tap="action = ''">取消</button
        ><button
          class="staff-primary"
          :disabled="submitting || !targetTable || !reason"
          :loading="submitting"
          @tap="confirmChange"
        >
          确认换桌</button
      ></view
    ></view
    >

    <view v-if="action === 'merge'" class="op-panel"
      ><text class="staff-section-title">并到哪张桌？</text
      ><text class="staff-caption">本桌全部订单并入在用桌一起点单与结账，原桌随后自动释放；双方须各有一笔未结订单。</text
      ><picker
        :range="mergeOptions"
        range-key="label"
        :value="targetIndex"
        :disabled="loading"
        @change="selectMergeTarget"
        ><view class="op-picker">{{ mergeOptions[targetIndex]?.label || '请选择在用桌' }} ⌄</view></picker
      ><view v-if="targetTable"
        ><text v-if="targetLoading" class="staff-caption">正在读取目标桌订单…</text
        ><text v-else-if="targetPreview && targetPreview.orders.length === 1" class="staff-caption"
          >目标桌 {{ targetTable.tableCode }} 有 {{ targetPreview.orders.length }} 笔订单，符合并桌条件。</text
        ><text v-else class="staff-caption op-warn"
          >目标桌当前 {{ targetPreview ? targetPreview.orders.length : '?' }} 笔订单，须恰好一笔才能并桌。</text
        ></view
      ><text class="field-label">并桌原因（必填）</text
      ><textarea v-model.trim="reason" :disabled="submitting" maxlength="200" placeholder="如两桌客人是一起的" /><view
        class="op-actions"
        ><button class="staff-plain" :disabled="submitting" @tap="action = ''">取消</button
        ><button
          class="staff-primary"
          :disabled="submitting || !targetTable || !reason || !mergeable"
          :loading="submitting"
          @tap="confirmMerge"
        >
          确认并桌</button
      ></view
    ></view
    >

    <view v-if="action === 'split'" class="op-panel"
      ><text class="staff-section-title">分出哪些商品？</text
      ><text class="staff-caption">选中的数量将移到新桌单独点单结账；整条分出时已上桌数量随之迁移，赠饮不能拆分数量。</text
      ><view v-for="item in splitItems" :key="item.id" class="split-item"
        ><view class="order-line"
          ><text class="staff-caption"
            >{{ item.title }} {{ item.spec?.replace(/[,|]/g, ' / ') }} ×{{ item.number }} · 已上桌 {{ item.served }}</text
          ></view
        ><view class="split-controls"
          ><view class="split-stepper"
            ><button class="staff-plain" :disabled="submitting" @tap="setMove(item, moveOf(item) - 1)">−</button
            ><text class="staff-caption">分出 {{ moveOf(item) }}</text
            ><button class="staff-plain" :disabled="submitting" @tap="setMove(item, moveOf(item) + 1)">＋</button></view
          ><text v-if="moveOf(item) === item.number" class="staff-caption">整条分出 · 已上桌 {{ item.served }} 杯随迁</text
          ></view
        ><view v-if="moveOf(item) > 0 && moveOf(item) < item.number && item.served > 0" class="split-stepper"
          ><button class="staff-plain" :disabled="submitting" @tap="setServed(item, servedOf(item) - 1)">−</button
          ><text class="staff-caption">分出中已上桌 {{ servedOf(item) }}（最多 {{ Math.min(moveOf(item), item.served) }}）</text
          ><button class="staff-plain" :disabled="submitting" @tap="setServed(item, servedOf(item) + 1)">＋</button></view
        ></view
      ><picker
        :range="targetOptions"
        range-key="label"
        :value="targetIndex"
        :disabled="loading"
        @change="selectTarget"
        ><view class="op-picker">{{ targetOptions[targetIndex]?.label || '请选择分到的空桌' }} ⌄</view></picker
      ><text class="field-label">分桌原因（必填）</text
      ><textarea v-model.trim="reason" :disabled="submitting" maxlength="200" placeholder="如客人分开结账" /><view
        class="op-actions"
        ><button class="staff-plain" :disabled="submitting" @tap="action = ''">取消</button
        ><button
          class="staff-primary"
          :disabled="submitting || !targetTable || !reason || !splitReady"
          :loading="submitting"
          @tap="confirmSplit"
        >
          确认分桌</button
      ></view
    ></view
    >
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { staffTableList, staffTableClearV2 as staffTableClear, staffTableOperation, staffTableMergeRelease, staffTableOperationPreview } from '@/api/staff'

const tableId = ref('')
const tableCode = ref('')
const preview = ref(null)
const previewError = ref('')
const action = ref('')
const targets = ref([])
const targetIndex = ref(-1)
const targetPreview = ref(null)
const targetLoading = ref(false)
const allocations = ref({})
const reason = ref('')
const loading = ref(false)
const submitting = ref(false)
const pendingOperation = ref(null)
const operationError = ref('')
const operationKey = (owner = uni.getStorageSync('staffUserId')) => `pending-table-op:${owner}:${tableId.value}`
const executeOperation = async (kind, payload, title) => {
  const ownerId = uni.getStorageSync('staffUserId')
  if (!ownerId) return uni.showToast({ title: '请重新登录员工账号', icon: 'none' })
  const pending = { ownerId, kind, payload, title }
  try { uni.setStorageSync(operationKey(ownerId), pending) } catch {
    return uni.showToast({ title: '无法保存请求，请重试', icon: 'none' })
  }
  pendingOperation.value = pending
  await retryOperation()
}
const retryOperation = async () => {
  const pending = pendingOperation.value
  if (!pending || submitting.value || String(pending.ownerId) !== String(uni.getStorageSync('staffUserId'))) return
  const identity = uni.getStorageSync('staffAccessToken')
  const current = () => identity === uni.getStorageSync('staffAccessToken') && String(pending.ownerId) === String(uni.getStorageSync('staffUserId'))
  operationError.value = ''
  submitting.value = true
  try {
    if (pending.kind === 'clear') await staffTableClear(pending.payload)
    else if (pending.kind === 'merge-release') await staffTableMergeRelease(pending.payload)
    else await staffTableOperation(pending.payload)
    if (!current()) return
    uni.removeStorageSync(operationKey(pending.ownerId))
    pendingOperation.value = null
    uni.showToast({ title: pending.title, icon: 'success' })
    if (pending.kind === 'merge-release') {
      uni.redirectTo({ url: `/pages/order/detail?tableId=${pending.payload.targetTableId}` })
    } else setTimeout(() => uni.navigateBack(), 600)
  } catch (error) {
    if (!current()) return
    if (Number(error?.code) === 409 || Number(error?.code) === 400) {
      uni.removeStorageSync(operationKey(pending.ownerId))
      pendingOperation.value = null
      operationError.value = error.message?.trim() || '桌台操作被拒绝，请刷新后重新核对'
    }
    await loadPreview()
    uni.showToast({ title: pendingOperation.value ? '结果待核实，请重试原请求' : operationError.value, icon: 'none', duration: 3500 })
  } finally { submitting.value = false }
}

const stateMap = { 10: '历史待核对', 20: '待制作', 30: '制作中', 40: '已出品', 50: '已上桌', 60: '待结账' }
const stateText = (state) => stateMap[state] || '未知'
const money = (value) => Number(value || 0).toFixed(2)
const requestId = () => `${Date.now()}-${Math.random().toString(36).slice(2)}`
const label = (table) => `${table.tableCode} · ${table.areaName || '未分区'}`
const targetOptions = computed(() => [
  { label: action.value === 'split' ? '请选择分到的空桌' : '请选择目标空桌' },
  ...targets.value.map((table) => ({ label: label(table), tableId: table.tableId }))
])
const mergeOptions = computed(() => [
  { label: '请选择在用桌' },
  ...targets.value.map((table) => ({ label: label(table), tableId: table.tableId }))
])
const targetTable = computed(() => (targetIndex.value > 0 ? targets.value[targetIndex.value - 1] : null))
const splitItems = computed(() => (preview.value && preview.value.orders.length === 1 ? preview.value.orders[0].items : []))
const moveOf = (item) => allocations.value[item.id]?.quantity || 0
const servedOf = (item) => allocations.value[item.id]?.servedQuantity || 0
const splitReady = computed(() => {
  const chosen = Object.values(allocations.value).filter((a) => a.quantity > 0)
  if (!chosen.length) return false
  const total = splitItems.value.reduce((sum, item) => sum + item.number, 0)
  const moved = chosen.reduce((sum, a) => sum + a.quantity, 0)
  return moved > 0 && moved < total
})
// 并桌双方各恰好一笔未结订单（主订单批次模型）才可提交；目标桌订单数以预览为准
const mergeable = computed(() => !!targetPreview.value && targetPreview.value.orders.length === 1 && !!preview.value && preview.value.orders.length === 1)

const loadPreview = async () => {
  if (loading.value || !tableId.value) return
  const identity = uni.getStorageSync('staffAccessToken')
  loading.value = true
  try {
    const data = await staffTableOperationPreview(tableId.value)
    if (identity !== uni.getStorageSync('staffAccessToken')) return
    preview.value = data
    previewError.value = ''
  } catch (error) {
    if (identity !== uni.getStorageSync('staffAccessToken')) return
    preview.value = null
    previewError.value = '桌台订单暂不可用，请稍后重试'
  } finally {
    loading.value = false
  }
}
const resetPanel = () => {
  targetIndex.value = -1
  targetPreview.value = null
  reason.value = ''
  allocations.value = {}
}
const startChange = async () => {
  if (loading.value || submitting.value || pendingOperation.value) return
  loading.value = true
  try {
    const tables = await staffTableList()
    targets.value = (tables || []).filter((table) => table.tableId !== Number(tableId.value) && table.status === 0)
    if (!targets.value.length) return uni.showToast({ title: '暂无可用空桌，无法换桌', icon: 'none' })
    resetPanel()
    action.value = 'change'
  } finally {
    loading.value = false
  }
}
const startMerge = async () => {
  if (loading.value || submitting.value || pendingOperation.value) return
  loading.value = true
  try {
    const tables = await staffTableList()
    targets.value = (tables || []).filter(
      (table) => table.tableId !== Number(tableId.value) && table.status > 0 && table.status < 6
    )
    if (!targets.value.length) return uni.showToast({ title: '暂无在用桌台可并桌', icon: 'none' })
    resetPanel()
    action.value = 'merge'
  } finally {
    loading.value = false
  }
}
const selectTarget = ({ detail }) => {
  if (!loading.value) targetIndex.value = Number(detail.value)
}
const selectMergeTarget = async ({ detail }) => {
  if (loading.value) return
  targetIndex.value = Number(detail.value)
  targetPreview.value = null
  if (targetIndex.value <= 0 || !targetTable.value) return
  targetLoading.value = true
  try {
    targetPreview.value = await staffTableOperationPreview(targetTable.value.tableId)
  } catch {
    targetPreview.value = null
  } finally {
    targetLoading.value = false
  }
}
const setMove = (item, value) => {
  const quantity = Math.max(0, Math.min(item.number, value))
  const current = allocations.value[item.id] || { quantity: 0, servedQuantity: 0 }
  // 整条分出时已上桌数量必须随迁（服务端要求全量归属）；部分分出时超出部分截断
  const servedQuantity = quantity === item.number ? item.served : Math.min(current.servedQuantity, Math.min(quantity, item.served))
  allocations.value = { ...allocations.value, [item.id]: { quantity, servedQuantity } }
}
const setServed = (item, value) => {
  const servedQuantity = Math.max(0, Math.min(Math.min(moveOf(item), item.served), value))
  allocations.value = { ...allocations.value, [item.id]: { quantity: moveOf(item), servedQuantity } }
}
const confirmChange = async () => {
  if (submitting.value || pendingOperation.value || !preview.value || !targetTable.value || !reason.value.trim()) return
  const identity = uni.getStorageSync('staffAccessToken')
  const orderIds = preview.value.orders.map((order) => order.id)
  if (!orderIds.length) return
  const payload = {
    action: 'CHANGE',
    sourceTableId: Number(tableId.value),
    targetTableId: targetTable.value.tableId,
    expectedVersions: Object.fromEntries(preview.value.orders.map((order) => [order.id, order.stateVersion])),
    requestId: requestId(),
    reason: reason.value
  }
  const { confirm } = await askModal(`换到 ${targetTable.value.tableCode}`, `整桌 ${orderIds.length} 笔订单与出品进度一起迁移，完成后原桌清空。`)
  if (!confirm || submitting.value || pendingOperation.value || identity !== uni.getStorageSync('staffAccessToken')) return
  await executeOperation('operate', payload, '换桌完成')
}
const confirmMerge = async () => {
  if (loading.value || submitting.value || pendingOperation.value || !targetTable.value || !reason.value.trim() || !mergeable.value) return
  const identity = uni.getStorageSync('staffAccessToken')
  const destination = { ...targetTable.value }
  const expectedSourceSession = preview.value?.businessSessionId
  const expectedTargetSession = targetPreview.value?.businessSessionId
  loading.value = true
  let sourceOrders, targetOrders, sourceSessionId, targetSessionId
  try {
    // 提交前重新预览双方桌台，expectedVersions 以最新版本组装，减少并发冲突
    const [source, target] = await Promise.all([
      staffTableOperationPreview(Number(tableId.value)),
      staffTableOperationPreview(destination.tableId)
    ])
    sourceOrders = source.orders
    targetOrders = target.orders
    sourceSessionId = source.businessSessionId
    targetSessionId = target.businessSessionId
  } catch {
    return uni.showToast({ title: '桌台状态读取失败，请稍后重试', icon: 'none' })
  } finally {
    loading.value = false
  }
  if (sourceSessionId !== expectedSourceSession || targetSessionId !== expectedTargetSession)
    return uni.showToast({ title: '桌台已重新开台，请重新核对后操作', icon: 'none' })
  if (sourceOrders.length !== 1 || targetOrders.length !== 1 || !sourceSessionId || !targetSessionId)
    return uni.showToast({ title: '并桌双方须各有一笔未结订单，请刷新后重试', icon: 'none' })
  const payload = {
    action: 'MERGE',
    sourceTableId: Number(tableId.value),
    targetTableId: destination.tableId,
    expectedSourceSessionId: sourceSessionId,
    expectedTargetSessionId: targetSessionId,
    expectedVersions: Object.fromEntries([...sourceOrders, ...targetOrders].map((order) => [order.id, order.stateVersion])),
    requestId: requestId(),
    reason: reason.value
  }
  const { confirm } = await askModal(
    `并到 ${destination.tableCode}`,
    `确认客人已全部移到 ${destination.tableCode}、原桌可再次接待。全部未结消费并入目标桌，原桌立即释放；请重新扫目标桌码继续点单，并核对旧小票桌号。`
  )
  if (!confirm || submitting.value || pendingOperation.value || identity !== uni.getStorageSync('staffAccessToken')) return
  await executeOperation('merge-release', payload, '并桌完成，原桌已释放')
}
const confirmSplit = async () => {
  if (submitting.value || pendingOperation.value || !preview.value || !targetTable.value || !reason.value.trim() || !splitReady.value) return
  const identity = uni.getStorageSync('staffAccessToken')
  const order = preview.value.orders[0]
  const itemAllocations = Object.entries(allocations.value)
    .filter(([, a]) => a.quantity > 0)
    .map(([itemId, a]) => ({ itemId: Number(itemId), quantity: a.quantity, servedQuantity: a.servedQuantity }))
  const payload = {
    action: 'SPLIT',
    sourceTableId: Number(tableId.value),
    targetTableId: targetTable.value.tableId,
    orderId: order.id,
    expectedVersions: { [order.id]: order.stateVersion },
    itemAllocations,
    requestId: requestId(),
    reason: reason.value
  }
  const movedCount = itemAllocations.reduce((sum, a) => sum + a.quantity, 0)
  const { confirm } = await askModal(
    `分到 ${targetTable.value.tableCode}`,
    `${movedCount} 份商品移到新桌单独点单结账，原桌保留其余商品；已上桌归属按确认数量记录。`
  )
  if (!confirm || submitting.value || pendingOperation.value || identity !== uni.getStorageSync('staffAccessToken')) return
  await executeOperation('operate', payload, '分桌完成')
}
const startSplit = async () => {
  if (loading.value || submitting.value || pendingOperation.value) return
  if (!preview.value || preview.value.orders.length !== 1)
    return uni.showToast({ title: '该桌须恰好一笔未结订单才能分桌', icon: 'none' })
  loading.value = true
  try {
    const tables = await staffTableList()
    targets.value = (tables || []).filter((table) => table.tableId !== Number(tableId.value) && table.status === 0)
    if (!targets.value.length) return uni.showToast({ title: '暂无可用空桌，无法分桌', icon: 'none' })
    resetPanel()
    preview.value.orders[0].items.forEach((item) => {
      allocations.value = { ...allocations.value, [item.id]: { quantity: 0, servedQuantity: 0 } }
    })
    action.value = 'split'
  } finally {
    loading.value = false
  }
}
const askModal = (title, content) =>
  new Promise((resolve) =>
    uni.showModal({ title, content, success: resolve, fail: () => resolve({ confirm: false }) })
  )
const startClear = async () => {
  if (loading.value || submitting.value || pendingOperation.value) return
  const identity = uni.getStorageSync('staffAccessToken')
  if (!preview.value || preview.value.orders.length || !preview.value.businessSessionId || preview.value.table.status === 0)
    return uni.showToast({ title: '请先结清订单；空台无需清台', icon: 'none' })
  const payload = { tableId: Number(tableId.value), expectedSessionId: preview.value.businessSessionId, requestId: requestId() }
  const { confirm } = await askModal(
    '确认清台',
    '仅在该桌订单已全部结清后生效；存在未结订单时服务端会拒绝。清台后桌台回到空台状态。'
  )
  if (!confirm || submitting.value || pendingOperation.value || identity !== uni.getStorageSync('staffAccessToken')) return
  await executeOperation('clear', payload, '已清台')
}
onLoad(async (option) => {
  tableId.value = option.tableId || ''
  tableCode.value = decodeURIComponent(option.tableCode || '')
  pendingOperation.value = uni.getStorageSync(operationKey()) || null
  await loadPreview()
  if (pendingOperation.value) return
  if (option.action === 'clear') return startClear()
  if (option.action === 'merge') return startMerge()
  if (option.action === 'split') return startSplit()
})
</script>

<style lang="scss" scoped>
.table-op {
  padding-bottom: 48rpx;
}
.op-header {
  display: flex;
  align-items: center;
  gap: 20rpx;
  margin-bottom: 18rpx;
}
.op-header .staff-caption {
  margin-top: 10rpx;
}
.header-label {
  color: var(--gothic-text-secondary);
  font-size: 28rpx;
  font-weight: 400;
}
.preview-card {
  padding: 26rpx;
}
.preview-order {
  display: flex;
  flex-direction: column;
  gap: 8rpx;
  padding: 18rpx 0;
  border-bottom: 1rpx solid var(--gothic-border-light);
}
.order-line {
  display: flex;
  justify-content: space-between;
  gap: 16rpx;
}
.item-line {
  overflow-wrap: anywhere;
}
.op-actions {
  display: flex;
  gap: 16rpx;
  margin: 24rpx 0;
}
.op-actions button {
  flex: 1;
}
.op-panel {
  display: flex;
  flex-direction: column;
  gap: 18rpx;
  margin-top: 8rpx;
  padding: 28rpx 26rpx;
  border: 1rpx solid var(--gothic-border);
  border-radius: 20rpx;
  background: var(--gothic-card-bg);
}
.op-picker {
  padding: 22rpx;
  min-height: max(88rpx, 44px);
  border: 1rpx solid var(--gothic-border);
  border-radius: 14rpx;
  background: var(--gothic-card-sub-bg);
  font-size: 28rpx;
}
.op-panel textarea {
  box-sizing: border-box;
  width: 100%;
  min-height: 132rpx;
  padding: 20rpx;
  border-radius: 14rpx;
  background: var(--gothic-card-sub-bg);
  font-size: 26rpx;
  line-height: 1.5;
}
.field-label {
  font-size: 26rpx;
  font-weight: 600;
}
.op-panel .op-actions {
  margin: 0;
}
.op-warn {
  color: var(--gothic-warning);
}
.split-item {
  display: flex;
  flex-direction: column;
  gap: 12rpx;
  padding-bottom: 16rpx;
  border-bottom: 1rpx solid var(--gothic-border-light);
}
.split-controls {
  display: flex;
  flex-direction: column;
  gap: 8rpx;
}
.split-stepper {
  display: flex;
  align-items: center;
  gap: 16rpx;
}
.split-stepper button {
  min-width: 72rpx;
  min-height: 0;
  padding: 0 16rpx;
  font-size: 28rpx;
  line-height: 2;
}
</style>
