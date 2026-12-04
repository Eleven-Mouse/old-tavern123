<template>
  <uv-navbar title="本桌账单详情" :fixed="false" left-arrow @leftClick="$onClickLeft" />
  <view class="table-checkout">
    <view v-if="error" class="checkout-notice"><text>{{ error }}</text><button @tap="refresh">重新加载</button></view>
    <table-receipt v-if="bill" :bill="bill" @detail="openOrder" />
    <view v-if="settlement" class="checkout-panel">
      <text class="checkout-title">{{ statusTitle }}</text>
      <text class="checkout-caption">{{ statusHint }}</text>
      <text class="checkout-caption">本次结算 ¥{{ money(settlement.amount) }}</text>
      <text class="checkout-caption">结算单号 {{ settlement.settlementNo }}</text>
      <text v-if="settlement.status === 'PAID'" class="checkout-caption">订单实际到账金额达到有效顾客人数 × 98 元时，符合条件的顾客可在到账后 10 分钟内抽奖。</text>
      <button v-if="settlement.status === 'PAID' && main.isLogin" @tap="openLottery">查看抽奖机会与记录</button>
      <template v-if="settlement.status === 'ONLINE_PENDING'">
        <button class="checkout-primary" :disabled="busy" @tap="reconcile(false)">查询付款结果</button>
        <button v-if="canRetry" :disabled="busy" @tap="pay(settlement.payType)">继续原付款</button>
        <button :disabled="busy" @tap="reconcile(true)">关闭线上付款并转线下</button>
      </template>
      <button v-if="settlement.status === 'OFFLINE_PENDING'" :disabled="busy" @tap="cancelOffline">撤销结账，继续点单</button>
    </view>
    <view v-else-if="bill" class="checkout-panel">
      <text class="checkout-title">整桌一起结账</text>
      <text class="checkout-caption">核对本桌酒水与金额后，一次支付全部未付订单。</text>
      <text v-if="!canSettle" class="checkout-caption">{{ reason }}</text>
      <button v-if="canWechat" class="checkout-primary" :disabled="busy || !canSettle" @tap="pay('weixin')">微信支付 ¥{{ money(bill.unpaidAmount) }}</button>
      <button v-if="canAlipay" class="checkout-primary" :disabled="busy || !canSettle" @tap="pay('alipay')">支付宝支付 ¥{{ money(bill.unpaidAmount) }}</button>
      <button :disabled="busy || !canSettle" @tap="pay('offline')">线下结账 · 呼叫服务员</button>
      <text class="checkout-caption">线下由服务员展示商户收款码，核实到账后确认。</text>
    </view>
    <button class="checkout-menu" :disabled="busy" @tap="continueOrdering">返回点单</button>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { useMainStore } from '@/store/store'
import { isWeixin } from '@/utils/util'
import { DINE_ONLINE_PAYMENT_ENABLED } from '@/config'
import TableReceipt from '@/components/table-receipt/table-receipt.vue'
import { createOrderUpdates } from '@/utils/order-updates'
import { tableCheckoutPreviewV2 as tableCheckoutPreview, tableCheckoutOffline, tableCheckoutOnline, tableCheckoutReconcile,
  tableCheckoutSwitchOffline, tableCheckoutCancelOffline } from '@/api/table-checkout'

const main = useMainStore()
const bill = ref(null)
const settlement = ref(null)
const busy = ref(false)
const error = ref('')
const canSettle = ref(false)
const reason = ref('')
const snapshot = ref('')
const canWechat = ref(DINE_ONLINE_PAYMENT_ENABLED)
const canAlipay = ref(false)
const requestId = ref('')
let context = null
let visible = false
let generation = 0
let timer
let refreshing
let refreshPending = false
let confirming = false
const updates = createOrderUpdates({ token: () => main.token || '', refresh: () => refresh() })
const money = value => Number(value || 0).toFixed(2)
const openLottery = () => uni.navigateTo({ url: '/pages-user/mine/lottery' })
const storageKey = () => `table-checkout-${context.tableId}`
const statusTitle = computed(() => ({ ONLINE_PENDING: '付款结果确认中', OFFLINE_PENDING: '已呼叫服务员', PAID: '本桌已结清', CLOSED: '本次结账已撤销' }[settlement.value?.status] || '账单待更新'))
const statusHint = computed(() => ({ ONLINE_PENDING: '以商户到账结果为准。请勿重复付款，确认关闭后才能转线下。', OFFLINE_PENDING: '请按本次结算金额支付；服务员核实到账后会整桌确认。', PAID: '付款已确认，感谢光临。', CLOSED: '可重新核对账单后结账。' }[settlement.value?.status] || ''))
const canRetry = computed(() => !!requestId.value && (settlement.value?.payType === 'weixin' ? canWechat.value : canAlipay.value))
const remember = () => uni.setStorageSync(storageKey(), { ...context, requestId: requestId.value, settlement: settlement.value, bill: bill.value })
const applySettlement = value => {
  settlement.value = value ? { settlementNo: value.settlementNo, status: value.status, amount: value.amount, payType: value.payType, channel: value.channel } : null
  if (value?.status === 'CLOSED') {
    settlement.value = null
    requestId.value = ''
  }
  remember()
}
const request = () => ({ ...context, snapshot: snapshot.value, requestId: requestId.value, settlementNo: settlement.value?.settlementNo })
const schedule = () => {
  clearTimeout(timer)
  if (visible && settlement.value?.status !== 'PAID') timer = setTimeout(refresh, 5000)
}

onLoad(() => {
  const table = main.tableInfo || {}
  if (!table.tableId || !table.sessionToken) {
    error.value = '请先扫描桌码，再查看本桌账单'
    return
  }
  context = { tableId: table.tableId, tableSessionToken: table.sessionToken }
  const saved = uni.getStorageSync(storageKey())
  if (saved?.tableSessionToken === context.tableSessionToken) {
    requestId.value = saved.requestId || ''
    settlement.value = saved.settlement || null
    bill.value = saved.bill || null
  }
  // #ifdef H5
  canWechat.value = DINE_ONLINE_PAYMENT_ENABLED && !isWeixin()
  canAlipay.value = DINE_ONLINE_PAYMENT_ENABLED && !isWeixin()
  // #endif
})
onShow(() => { visible = true; updates.start(); refresh() })
const stop = () => { visible = false; generation++; clearTimeout(timer); updates.stop() }
onHide(stop)
onUnload(stop)

function refresh() {
  if (!context || busy.value || confirming || !visible) return Promise.resolve()
  refreshPending = true
  if (refreshing) return refreshing
  refreshing = (async () => {
    while (refreshPending && visible && !busy.value && !confirming) {
      refreshPending = false
      await refreshOnce()
    }
  })().finally(() => { refreshing = undefined })
  return refreshing
}

async function refreshOnce() {
  if (!context || busy.value || confirming || !visible) return
  const current = ++generation
  try {
    if (settlement.value && settlement.value.status !== 'CLOSED') {
      const result = await tableCheckoutReconcile(request())
      if (current !== generation) return
      applySettlement(result)
      if (result.status === 'PAID') { error.value = ''; return }
    }
    const result = await tableCheckoutPreview(context)
    if (current !== generation) return
    if (JSON.stringify(bill.value) !== JSON.stringify(result.bill)) bill.value = result.bill
    snapshot.value = result.snapshot
    canSettle.value = result.canSettle
    reason.value = result.reason
    settlement.value = result.settlement
    error.value = ''
    remember()
  } catch (e) {
    if (current === generation) { error.value = '账单暂未更新，请重试或联系服务员'; canSettle.value = false }
  } finally { if (current === generation) schedule() }
}

const confirmAction = async options => {
  confirming = true
  generation++
  clearTimeout(timer)
  try { return await uni.showModal(options) }
  finally { confirming = false; schedule() }
}

async function pay(type) {
  if (type !== 'offline' && !DINE_ONLINE_PAYMENT_ENABLED) {
    error.value = '当前仅支持商户码线下收款，请联系服务员结账'
    return
  }
  if (busy.value || confirming || !context || (!settlement.value && !canSettle.value)) return
  const { confirm } = await confirmAction({ title: '确认整桌结账', content: `本次支付 ¥${money(settlement.value?.amount ?? bill.value.unpaidAmount)}，包含本桌全部待付订单。` })
  if (!confirm || busy.value) return
  busy.value = true
  generation++
  clearTimeout(timer)
  if (!requestId.value) requestId.value = `tb-${Date.now()}-${Math.random().toString(36).slice(2, 14)}`
  remember()
  try {
    const data = { ...request(), payType: type, platform: 'h5' }
    // #ifdef MP-WEIXIN
    data.platform = 'mini'
    if (type === 'weixin') data.wxCode = (await uni.login({ provider: 'weixin' })).code
    // #endif
    const result = await (type === 'offline' ? tableCheckoutOffline : tableCheckoutOnline)(data)
    applySettlement(result)
    if (result.tradeType === 'JSAPI') {
      // #ifdef MP-WEIXIN
      await uni.requestPayment({ provider: 'wxpay', ...result.data, signType: result.data.signType || 'MD5' })
      // #endif
    } else if (result.tradeType === 'MWEB') {
      // #ifdef H5
      location.href = result.data
      // #endif
    } else if (result.tradeType === 'WAP') {
      // #ifdef H5
      const container = document.createElement('div')
      container.innerHTML = result.data
      document.body.appendChild(container)
      container.querySelector('form')?.submit()
      // #endif
    }
  } catch (e) {
    uni.showToast({ title: '请核对账单与付款进度，勿重复付款', icon: 'none' })
  } finally { busy.value = false; await refresh() }
}

async function reconcile(switchOffline) {
  if (busy.value || confirming || !settlement.value) return
  if (switchOffline) {
    const { confirm } = await confirmAction({ title: '转线下结账', content: '先查询并关闭原线上交易。确认未收款且已关闭后，才会呼叫服务员。' })
    if (!confirm || busy.value) return
  }
  busy.value = true
  generation++
  try {
    const result = await (switchOffline ? tableCheckoutSwitchOffline : tableCheckoutReconcile)(request())
    applySettlement(result)
    if (result.message) uni.showToast({ title: result.message, icon: 'none' })
  } finally { busy.value = false; await refresh() }
}

async function cancelOffline() {
  if (busy.value || confirming) return
  const { confirm } = await confirmAction({ title: '撤销线下结账', content: '仅在尚未向服务员付款时撤销。若已支付商户收款码，请等待服务员核实到账。' })
  if (!confirm || busy.value) return
  busy.value = true
  generation++
  try { applySettlement(await tableCheckoutCancelOffline(request())) }
  finally { busy.value = false; await refresh() }
}
const openOrder = number => uni.navigateTo({ url: `/pages-order/orders/detail?id=${encodeURIComponent(number)}&guest=1` })
const continueOrdering = () => uni.switchTab({ url: '/pages/menu/menu' })
</script>

<style lang="scss" scoped>
.table-checkout { padding: 24rpx 28rpx calc(40rpx + env(safe-area-inset-bottom)); background: $bg-page; min-height: 100vh; color: $text-color-base; }
.checkout-panel, .checkout-notice { display: flex; flex-direction: column; gap: 20rpx; margin-top: 28rpx; padding: 28rpx; border: 1rpx solid $border-color; border-radius: 18rpx; background: $bg-color; }
.checkout-title { font-family: $font-heading; font-size: 32rpx; }
.checkout-caption { font-size: 24rpx; color: $text-color-assist; line-height: 1.8; overflow-wrap: break-word; }
button { width: 100%; margin: 0; font-size: 27rpx; border-radius: 12rpx; background: $bg-color-grey; color: $text-color-base; }
button::after { border: 0; }
button[disabled] { opacity: .45; color: $text-color-assist; background: $bg-color-grey; }
.checkout-primary { background: $color-primary-gradient; color: $color-on-primary; font-weight: 600; }
.checkout-menu { margin-top: 28rpx; }
</style>
