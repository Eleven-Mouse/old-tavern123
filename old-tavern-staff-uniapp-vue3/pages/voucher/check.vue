<template>
  <view class="page staff-page">
    <text class="staff-kicker">VOUCHER REGISTRATION</text>
    <text class="staff-heading">验券登记</text>
    <text class="staff-caption voucher-intro">先登记，再核对；登记不代表核销成功。</text>
    <view v-if="pendingRegistration" class="card">
      <text>正在核实登记结果，请勿重复提交或更换编号。</text>
      <button class="staff-secondary" :disabled="submitting" @tap="lookupRegistration">查原登记结果</button>
      <button v-if="canRetryRegistration" class="staff-secondary" :disabled="submitting" @tap="check">使用原编号重试登记</button>
    </view>
    <view v-if="registrationResult" class="card">
      <text>{{ registrationResult.message }}</text><text>记录编号 #{{ registrationResult.recordId }} · 实际抵扣 ¥0.00</text>
    </view>
    <view class="card">
      <text class="result-title">登记券码</text>
      <text class="staff-notice">平台核销尚未接通，登记后待核对，暂不抵扣订单金额。</text>
      <picker :range="platformOptions" range-key="name" :value="platformIndex" :disabled="submitting || !!pendingRegistration" @change="selectPlatform">
        <view class="voucher-picker">{{ platformOptions[platformIndex]?.name || '请确认券所属平台' }} ⌄</view>
      </picker>
      <text class="staff-caption">{{ platformOptions[platformIndex]?.message || '请选择平台；未接通平台仅登记待核对，不抵扣。' }}</text>
      <view class="field">
        <text class="field-label">1 · 扫描或输入券码</text>
        <input
          v-model.trim="voucherCode"
          :disabled="submitting || !!pendingRegistration"
          placeholder="扫描或输入券码"
          placeholder-class="placeholder"
        />
      </view>
      <view class="field">
        <text class="field-label">2 · 选择关联订单</text>
        <picker
          :range="voucherTableOptions"
          range-key="label"
          :value="voucherTableIndex"
          :disabled="submitting || orderLoading || !!pendingRegistration"
          @change="selectVoucherTable"
          ><view class="voucher-picker"
            >{{ voucherTableOptions[voucherTableIndex]?.label || '请选择桌台' }} ⌄</view
          ></picker
        >
        <text v-if="orderLoading" class="staff-caption">正在读取这桌的订单…</text>
        <picker
          v-if="voucherOrders.length"
          :range="voucherOrderOptions"
          range-key="label"
          :value="voucherOrderIndex"
          :disabled="submitting || orderLoading || !!pendingRegistration"
          @change="selectVoucherOrder"
          ><view class="voucher-picker"
            >{{ voucherOrderOptions[voucherOrderIndex]?.label || '请选择订单' }} ⌄</view
          ></picker
        >
        <text v-if="orderSelectionError" class="staff-caption">{{ orderSelectionError }}</text>
        <button
          class="staff-plain manual-toggle"
          :disabled="submitting || orderLoading || !!pendingRegistration"
          @tap="showManualOrder = !showManualOrder"
        >
          {{ showManualOrder ? '收起手动输入' : '找不到订单？手动输入 ID' }}
        </button>
        <input
          v-if="showManualOrder"
          v-model="orderId"
          type="number"
          :disabled="submitting || orderLoading || !!pendingRegistration"
          placeholder="输入堂食订单 ID"
          placeholder-class="placeholder"
          @input="voucherOrderIndex = 0"
        />
      </view>
      <view class="field">
        <text class="field-label">3 · 申请抵扣金额</text>
        <input
          v-model="amount"
          :disabled="submitting || !!pendingRegistration"
          type="digit"
          placeholder="申请抵扣金额（待核对）"
          placeholder-class="placeholder"
        />
      </view>
      <view class="actions">
        <button class="btn btn--ghost" :disabled="submitting || !!pendingRegistration" @tap="scan">扫码识别</button>
        <button class="btn btn--primary" :disabled="submitting" @tap="preCheck">
          查询登记信息
        </button>
      </view>
      <button class="btn btn--warn" :loading="submitting" :disabled="submitting" @tap="check">
        登记待核对
      </button>
    </view>
    <view v-if="result" class="card">
      <text class="result-title">券面信息</text>
      <view class="result-row"
        ><text class="result-label">平台</text><text>{{ result.platform }}</text></view
      >
      <view class="result-row"
        ><text class="result-label">登记金额（待核实）</text
        ><text class="result-value">¥{{ result.voucherAmount }}</text></view
      >
      <view class="result-row"
        ><text class="result-label">已核销</text><text>¥{{ result.usedAmount }}</text></view
      >
      <view class="result-row">
        <text class="result-label">状态</text>
        <text class="tag tag--pending">待平台核对，尚未抵扣</text>
      </view>
    </view>
    <view class="card">
      <view class="history-head"
        ><text class="result-title">今日验券记录</text
        ><text class="refresh" @tap="loadHistory">刷新</text></view
      >
      <view v-for="item in history" :key="item.id" class="history-row"
        ><text>订单 #{{ item.orderId }}</text
        ><text>{{ item.action === 5 ? '申请' : '金额' }} ¥{{ item.amount }}</text
        ><text>{{ actionText(item.action) }}</text
        ><text>{{ item.createTime }}</text></view
      >
      <text v-if="!history.length" class="empty">暂无核销记录</text>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import {
  staffVoucherHistory,
  staffVoucherPreCheck,
  staffTableList,
  staffTableOrderSnapshot
} from '@/api/staff'
import { voucherCapabilities, registerVoucher, voucherRegistrationResult } from '@/api/voucher-registration'
const platformOptions = ref([{ name: '请选择平台', platform: '' }])
const platformIndex = ref(0)
const pendingRegistration = ref(null), registrationResult = ref(null), canRetryRegistration = ref(false)
const storageKey = () => `staff-voucher-pending-${uni.getStorageSync('staffUserId')}`
const selectPlatform = ({ detail }) => { if (!pendingRegistration.value) { platformIndex.value = Number(detail.value); result.value = null } }
const voucherCode = ref('')
const orderId = ref('')
const amount = ref('')
const result = ref(null)
const history = ref([])
const submitting = ref(false)
const voucherTables = ref([]),
  voucherTableIndex = ref(0),
  voucherOrders = ref([]),
  voucherOrderIndex = ref(0)
const orderLoading = ref(false),
  showManualOrder = ref(false),
  orderSelectionError = ref('')
const voucherTableOptions = computed(() => [
  { label: '请选择桌台' },
  ...voucherTables.value.map((table) => ({
    ...table,
    label: `${table.tableCode} · ${table.areaName || '未分区'}`
  }))
])
const voucherOrderOptions = computed(() => [
  { label: '请选择订单' },
  ...voucherOrders.value.map((order) => ({
    ...order,
    label: `订单 ${order.orderNo || order.orderId}`
  }))
])
const loadVoucherTables = async () => {
  try {
    voucherTables.value = (await staffTableList()) || []
  } catch {
    orderSelectionError.value = '桌台读取失败，可手动输入订单 ID。'
  }
}
const selectVoucherTable = async ({ detail }) => {
  if (submitting.value || orderLoading.value) return
  voucherTableIndex.value = Number(detail.value)
  voucherOrderIndex.value = 0
  voucherOrders.value = []
  orderId.value = ''
  result.value = null
  orderSelectionError.value = ''
  const table = voucherTableOptions.value[voucherTableIndex.value]
  if (!table?.tableId) return
  orderLoading.value = true
  try {
    voucherOrders.value = (await staffTableOrderSnapshot(table.tableId)).orders || []
    if (voucherOrders.value.length === 1) {
      voucherOrderIndex.value = 1
      orderId.value = String(voucherOrders.value[0].orderId)
    }
    if (!voucherOrders.value.length) orderSelectionError.value = '这桌暂无进行中订单，请确认桌号。'
  } catch {
    orderSelectionError.value = '订单读取失败，请重新选择桌台或手动输入 ID。'
  } finally {
    orderLoading.value = false
  }
}
const selectVoucherOrder = ({ detail }) => {
  if (submitting.value || orderLoading.value) return
  voucherOrderIndex.value = Number(detail.value)
  orderId.value = String(voucherOrderOptions.value[voucherOrderIndex.value]?.orderId || '')
  result.value = null
}
let lastPayload = ''
let pendingRequestId = ''
const request = () => {
  const data = {
    voucherCode: voucherCode.value,
    platform: platformOptions.value[platformIndex.value]?.platform || '',
    orderId: Number(orderId.value),
    amount: Number(amount.value)
  }
  const payload = JSON.stringify(data)
  if (payload !== lastPayload) {
    lastPayload = payload
    pendingRequestId = `${Date.now()}-${Math.random().toString(36).slice(2)}`
  }
  return { ...data, requestId: pendingRequestId }
}
const valid = () =>
  !!platformOptions.value[platformIndex.value]?.platform &&
  voucherCode.value &&
  Number.isSafeInteger(Number(orderId.value)) &&
  Number(orderId.value) > 0 &&
  Number.isFinite(Number(amount.value)) &&
  Number(amount.value) > 0
const actionText = (action) =>
  ({ 1: '预校验', 2: '核销', 3: '撤销', 4: '补验证', 5: '待核对（未抵扣）' })[action] || '未知'
const loadHistory = async () => {
  history.value = (await staffVoucherHistory()) || []
}
const scan = () =>
  uni.scanCode({
    success: ({ result: code }) => {
      voucherCode.value = code
      const detected = /^DY/i.test(code) ? 'douyin' : /^DP/i.test(code) ? 'dianping' : /^MT/i.test(code) ? 'meituan' : ''
      platformIndex.value = Math.max(0, platformOptions.value.findIndex(p => p.platform === detected))
    }
  })
const preCheck = async () => {
  if (submitting.value || orderLoading.value || pendingRegistration.value) return
  if (!valid()) return uni.showToast({ title: '请补全券码、订单和金额', icon: 'none' })
  submitting.value = true
  try {
    result.value = await staffVoucherPreCheck({
      ...request(),
      requestId: `pre-${Date.now()}-${Math.random().toString(36).slice(2)}`
    })
  } finally {
    submitting.value = false
  }
}
const showRegistration = async data => {
  registrationResult.value = data
  pendingRegistration.value = null
  uni.removeStorageSync(storageKey())
  result.value = null
  await loadHistory()
}
const lookupRegistration = async () => {
  if (!pendingRegistration.value || submitting.value) return
  submitting.value = true
  try {
    const data = await voucherRegistrationResult(pendingRegistration.value.requestId)
    if (data.status === 'REGISTERED') await showRegistration(data)
    else { canRetryRegistration.value = data.status === 'NOT_FOUND'; uni.showToast({ title: data.message, icon: 'none' }) }
  } catch (e) { uni.showToast({ title: e.message, icon: 'none' }) }
  finally { submitting.value = false }
}
const check = async () => {
  if (submitting.value || orderLoading.value) return
  if (pendingRegistration.value && !canRetryRegistration.value) return lookupRegistration()
  if (!pendingRegistration.value && !valid()) return uni.showToast({ title: '请确认平台、券码、订单和登记金额', icon: 'none' })
  submitting.value = true
  try {
    const data = pendingRegistration.value || request()
    uni.setStorageSync(storageKey(), data)
    pendingRegistration.value = data
    canRetryRegistration.value = false
    const response = await registerVoucher(data)
    await showRegistration(response)
    uni.showToast({ title: '已登记待核对，未抵扣', icon: 'none' })
  } catch (e) {
    if (e.business) { pendingRegistration.value = null; uni.removeStorageSync(storageKey()) }
    uni.showToast({ title: e.message || '保存失败，未提交', icon: 'none' })
  } finally { submitting.value = false }
}
onLoad(async () => {
  await Promise.allSettled([loadHistory(), loadVoucherTables(), voucherCapabilities().then(data => { platformOptions.value = [platformOptions.value[0], ...data] })])
  const pending = uni.getStorageSync(storageKey())
  if (pending) {
    voucherCode.value = pending.voucherCode; orderId.value = String(pending.orderId); amount.value = String(pending.amount)
    platformIndex.value = Math.max(0, platformOptions.value.findIndex(p => p.platform === pending.platform))
    pendingRegistration.value = pending
    await lookupRegistration()
  }
})
</script>

<style lang="scss" scoped>
.page {
  min-height: 100vh;
  padding: 32rpx;
  background: var(--gothic-page-bg);
}
.card {
  display: flex;
  flex-direction: column;
  gap: 24rpx;
  padding: 32rpx;
  margin-bottom: 24rpx;
  color: var(--gothic-text);
  border: 1rpx solid var(--gothic-border);
  border-radius: 12rpx;
  background: var(--gothic-card-bg);
}
.title,
.result-title {
  color: var(--gothic-text);
  font-size: 36rpx;
  font-weight: 600;
  letter-spacing: 1rpx;
}
.history-head,
.history-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12rpx;
}
.history-head {
  padding-bottom: 16rpx;
  border-bottom: 1rpx solid var(--gothic-border-light);
}
.history-row {
  color: var(--gothic-text-secondary);
  font-size: 22rpx;
  padding-bottom: 16rpx;
  border-bottom: 1rpx solid var(--gothic-border-light);
}
.refresh {
  color: var(--gothic-gold-text);
  font-size: 24rpx;

  &:active {
    color: var(--gothic-gold-text-hover);
  }
}
.empty {
  color: var(--gothic-text-secondary);
  text-align: center;
}
.result-title {
  padding-bottom: 16rpx;
  border-bottom: 1rpx solid var(--gothic-border-light);
  font-size: 30rpx;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 12rpx;
}
.field-label {
  color: var(--gothic-text-secondary);
  font-size: 24rpx;
  letter-spacing: 0.5rpx;
}
input {
  height: 88rpx;
  padding: 0 24rpx;
  color: var(--gothic-text);
  border: 1rpx solid var(--gothic-border);
  border-radius: 8rpx;
  background: var(--gothic-card-sub-bg);
  transition: border-color 0.2s;

  &:focus {
    border-color: var(--gothic-gold);
  }
}
.placeholder {
  color: var(--gothic-text-disabled);
}
.actions {
  display: flex;
  gap: 24rpx;
}
.btn {
  margin: 0;
  height: 88rpx;
  line-height: 88rpx;
  border-radius: 8rpx;
  font-size: 28rpx;
  font-weight: 600;
  &::after {
    border: none;
  }
  &--ghost {
    flex: 1;
    color: var(--gothic-gold-text);
    border: 1rpx solid var(--gothic-gold-border-soft);
    background: var(--gothic-gold-soft);

    &:active {
      color: var(--gothic-gold-text-hover);
      background: rgba(184, 146, 74, 0.2);
    }
  }
  &--primary {
    flex: 1;
    color: var(--gothic-on-gold);
    background: var(--gothic-gold);

    &:active {
      background: var(--gothic-gold-active);
    }
  }
  &--warn {
    color: var(--gothic-on-gold);
    background: var(--gothic-warning);

    &:active {
      background: var(--gothic-gold-active);
    }
  }
}
.result-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 16rpx;
  border-bottom: 1rpx solid var(--gothic-border-light);
  font-size: 28rpx;
}
.result-label {
  color: var(--gothic-text-secondary);
}
.result-value {
  color: var(--gothic-warning);
  font-weight: 600;
}
.tag {
  padding: 4rpx 16rpx;
  border-radius: 8rpx;
  font-size: 22rpx;
  &--ok {
    color: var(--gothic-success);
    background: rgba(74, 124, 89, 0.14);
  }
  &--pending {
    color: var(--gothic-warning);
    background: rgba(179, 130, 46, 0.2);
  }
}

.page.staff-page {
  padding: 32rpx 28rpx 48rpx;
}
.voucher-intro {
  margin: 12rpx 0 28rpx;
}
.page .card {
  padding: 26rpx;
  gap: 24rpx;
  border-radius: 24rpx;
  border-color: var(--gothic-border-light);
}
.page input {
  box-sizing: border-box;
  width: 100%;
  height: 96rpx;
  border-radius: 16rpx;
  font-size: 28rpx;
}
.page .actions {
  gap: 16rpx;
}
.page .actions button {
  flex: 1;
  padding: 0 12rpx;
  font-size: 24rpx;
}
.page .btn--primary {
  background: var(--staff-primary);
  color: var(--staff-on-primary);
}
.page .btn--ghost {
  color: var(--staff-primary);
  background: var(--staff-primary-soft);
  border: none;
}
.page .btn--warn {
  color: var(--gothic-warning);
  background: var(--staff-warning-bg);
  border: 1rpx solid var(--gothic-gold-border-soft);
}
.page .history-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12rpx;
  font-size: 24rpx;
  line-height: 1.6;
}
.page .history-row > text {
  overflow-wrap: anywhere;
}
.page .field-label {
  font-size: 26rpx;
  color: var(--gothic-text);
  font-weight: 600;
}
.voucher-picker {
  min-height: 96rpx;
  padding: 24rpx;
  border: 1rpx solid var(--gothic-border);
  border-radius: 16rpx;
  background: var(--gothic-card-sub-bg);
  font-size: 26rpx;
  overflow-wrap: anywhere;
}
.page .field .manual-toggle {
  justify-content: flex-start;
  min-height: 44px;
  padding: 0;
  font-size: 23rpx;
}
</style>
