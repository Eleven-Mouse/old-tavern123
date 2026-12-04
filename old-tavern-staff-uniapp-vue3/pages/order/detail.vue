<template>
  <view class="staff-page order-detail">
    <button v-if="permissions.tableOp" class="staff-secondary" :disabled="loading" @tap="openTableOperation">桌台操作 · 换桌 / 并桌 / 分桌 / 清台</button>
    <view v-if="pendingItemOp" class="staff-notice">上次订单调整结果待核实，请勿重复调整。<button class="staff-secondary" :disabled="loading" @tap="retryItemOp">核实原调整</button></view>
    <view class="detail-header"
      ><view
        ><text class="staff-kicker">TABLE SERVICE</text
        ><text class="staff-heading"
          >{{ tableCode || '桌台' }} <text class="header-label">订单处理</text></text
        ><text class="staff-caption"
          >{{ orders.length }} 笔进行中订单 · 按单核对，上桌后结账</text
        ></view
      ><button
        v-if="permissions.addItems"
        class="staff-primary"
        :disabled="loading"
        @tap="addItems"
      >
        ＋ 加单
      </button></view
    >
    <view class="sync-status" :class="{ 'staff-notice': syncState.stale }"
      ><text>{{
        syncState.stale
          ? '订单信息待更新，请刷新后操作。'
          : '订单信息自动更新'
      }}</text
      ><button class="staff-plain" :loading="manualRefreshing" :disabled="manualRefreshing || loading" @tap="manualRefresh">刷新</button></view
    >
    <view v-if="pendingServe" class="staff-notice">
      <text>有一次点单或上桌操作的结果尚未核实，请重试原请求。</text>
      <button class="staff-secondary" :disabled="loading" @tap="retryPendingServe">重试确认结果</button>
    </view>
    <button v-if="permissions.advance && waitingToServeCount > 0" class="staff-primary"
      :disabled="loading || syncState.stale || postWriteSyncing || !!pendingServe" @tap="serveTable">
      一键上桌（{{ waitingToServeCount }} 份）
    </button>
    <view class="bill-card staff-card">
      <template v-if="bill"
        ><view class="bill-title"
          ><text class="staff-section-title">{{ permissions.viewAll ? '整桌账单' : '本人订单账单' }}</text
          ><text class="staff-caption"
            >{{ bill.quantity }} 份 · {{ bill.orders.length }} 笔</text
          ></view
        ><view class="bill-amounts"
          ><view
            ><text class="staff-caption">待付合计</text
            ><text class="bill-unpaid">¥{{ billMoney(bill.unpaidAmount) }}</text></view
          ><view
            ><text class="staff-caption">已付</text
            ><text class="bill-paid">¥{{ billMoney(bill.paidAmount) }}</text></view
          ></view
        ><text v-if="Number(bill.onlinePendingAmount) > 0" class="staff-notice"
          >其中 ¥{{ billMoney(bill.onlinePendingAmount) }} 线上支付待确认，请勿重复收款。</text
        ><button class="bill-toggle staff-plain" @tap="showBill = !showBill">
          {{ showBill ? '收起清单 ⌃' : '查看可见订单清单与优惠 ⌄' }}</button
        ><view v-if="showBill" class="bill-lines"
          ><text class="staff-caption"
            >商品 ¥{{ billMoney(bill.originalAmount) }} · 优惠 ¥{{
              billMoney(bill.discountAmount)
            }}</text
          ><view v-for="entry in bill.orders" :key="entry.orderNo" class="bill-entry"
            ><text class="entry-title"
              >{{
                entry.onlinePending ? '线上待确认' : entry.paid ? '已付' : stateText(entry.state)
              }}
              · ¥{{ billMoney(entry.payableAmount) }}</text
            ><text class="staff-caption">订单 {{ entry.orderNo }}</text
            ><text v-for="line in entry.items" :key="line.id" class="staff-caption"
              >{{ line.title }} {{ line.spec }} ×{{ line.number }} · ¥{{ billMoney(line.lineAmount)
              }}{{ line.remark ? ' · ' + line.remark : '' }}</text
            ><text v-if="entry.remark" class="special-remark"
              >整单备注：{{ entry.remark }}</text
            ></view
          ></view
        ></template
      >
      <view v-else
        ><text class="staff-caption">{{ billError || '正在读取整桌账单…' }}</text
        ><button class="staff-secondary" @tap="loadBill()">重新读取账单</button></view
      >
    </view>
    <view v-if="tablePayment" class="settlement staff-card">
      <text class="staff-section-title">整桌结账 · {{ tablePayment.preview.orders.length }} 笔订单</text>
      <text class="settlement-amount">¥{{ billMoney(tablePayment.preview.payableAmount) }}</text>
      <text class="staff-caption">请顾客按整桌金额支付商户收款码，核实到账后一次确认。</text>
      <template v-if="usableCodes(tablePayment).length">
        <view class="payment-code-switch">
          <button v-if="usableCodes(tablePayment).length > 1" class="staff-plain code-nav" :disabled="tablePayment.codeIndex <= 0" @tap="tablePayment.codeIndex--">‹</button>
          <image :src="usableCodes(tablePayment)[tablePayment.codeIndex]" mode="aspectFit" class="payment-code" @tap="previewCodes(tablePayment)" @error="markCodeFailed(tablePayment)" />
          <button v-if="usableCodes(tablePayment).length > 1" class="staff-plain code-nav" :disabled="tablePayment.codeIndex >= usableCodes(tablePayment).length - 1" @tap="tablePayment.codeIndex++">›</button>
        </view>
        <text v-if="usableCodes(tablePayment).length > 1" class="staff-caption">{{ tablePayment.codeIndex + 1 }} / {{ usableCodes(tablePayment).length }} · 点击图片可放大</text>
      </template>
      <text v-else class="staff-notice">商户收款码未配置或无法加载，请联系管理员。</text>
      <button class="staff-primary" :disabled="loading || syncState.stale || !usableCodes(tablePayment).length" @tap="settleWholeTable">已核对到账，整桌确认</button>
    </view>
    <view class="staff-section-head"
      ><text class="staff-section-title">待服务订单</text
      ><text class="staff-caption">状态、饮品、操作分开查看</text></view
    >
    <view v-for="order in orders" :key="order.orderId" class="order-card staff-card">
      <view class="order-head"
        ><text class="order-number">订单 {{ order.orderNo || order.orderId }}</text
        ><text class="staff-badge" :class="{ 'badge-warn': order.orderState === 60 }">{{
          stateText(order.orderState)
        }}</text></view
      >
      <view class="order-context"
        ><text class="staff-caption">{{ order.dineModel === 2 ? '会员（可选）' : order.memberBound ? '已绑定会员' : '未绑定会员' }}</text
        ><button
          v-if="
            (order.dineModel === 2 ? memberBatches(order).length > 0 : !order.memberBound) &&
            permissions.operate &&
            order.orderState >= 10 &&
            order.orderState < 60
          "
          class="staff-plain"
          :disabled="loading || syncState.stale"
          @tap="order.dineModel === 2 ? memberBindingOrderId = memberBindingOrderId === order.orderId ? null : order.orderId : bindMember(order)"
        >
          绑定会员 ›
        </button></view
      >
      <view v-if="order.dineModel === 2 && memberBindingOrderId === order.orderId" class="next-action">
        <text class="staff-caption">选择要绑定会员的点单批次</text>
        <button v-for="batch in memberBatches(order)" :key="batch.batchId" class="staff-plain" :disabled="loading || syncState.stale" @tap="bindBatchMember(order, batch)">{{ batch.batchNo === 0 ? '首次下单' : `第 ${batch.batchNo} 次加单` }} →</button>
      </view>
      <view v-if="billEntry(order)?.remark" class="special-remark"
        >整单备注：{{ billEntry(order).remark }}</view
      ><view v-if="!billEntry(order)" class="staff-notice"
        >备注未同步，请刷新整桌账单后核对制作要求。</view
      >
      <view
        v-for="it in order.items"
        :data-order-timing-batch="it.batchId"
        :key="it.itemId"
        class="item"
        :class="{ 'item--refunded': it.number === 0 }"
        ><view class="item-top"
          ><view class="item-main"
            ><text class="item-name"
              >{{ it.title }} <text class="item-count">×{{ it.number }}</text></text
            ><text class="staff-caption"
              >{{ it.spec?.replace(/[,|]/g, ' / ') || '标准规格' }} · 单价 ¥{{
                billMoney(it.price)
              }}</text
            ></view
          ><button
            v-if="canAdjust(order, it) && it.number > 0"
            class="item-menu staff-plain"
            :disabled="loading"
            @tap="itemActions(order, it)"
          >
            调整 ⋯</button
          ><text v-else-if="it.number === 0" class="staff-caption">已退</text></view
        ><view v-if="billLine(order, it)?.remark" class="special-remark" role="note"
          ><text class="remark-heading">顾客备注 · 制作前请核对</text
          ><text>逐项备注：{{ billLine(order, it).remark }}</text></view
        ><view v-if="it.production && it.number > 0" class="production-counts"
          ><text>待制作 {{ it.production.pending }}</text
          ><text>制作中 {{ it.production.making }}</text
          ><text>已出品 {{ it.production.ready }}</text
          ><text v-if="order.dineModel === 2 && it.production.waitingToServe != null">已上桌 {{ it.production.served }} · 待上桌 {{ it.production.waitingToServe }}</text
          ><text v-else-if="order.dineModel === 2">上桌数量待人工核对</text></view
        ></view
      >
      <button v-if="order.batches?.length" class="staff-plain" @tap="expandedBatchOrderId = expandedBatchOrderId === order.orderId ? null : order.orderId">{{ expandedBatchOrderId === order.orderId ? '收起' : '查看' }}点单记录（{{ order.batches.length }}）</button>
      <view v-for="batch in order.batches || []" :key="batch.batchId">
        <text v-if="expandedBatchOrderId === order.orderId" class="staff-caption">{{ batch.batchNo === 0 ? '首次下单' : `第 ${batch.batchNo} 次加单` }} · {{ stateText(batch.state) }}</text>
        <text v-if="batch.remark" class="special-remark">本次备注：{{ batch.remark }}</text>
        <text v-if="expandedBatchOrderId === order.orderId && batch.serviceCard" class="staff-caption">{{ batch.serviceCard.levelName }} · {{ Number(batch.serviceCard.discount) * 10 }} 折 · 标签：{{ batch.serviceCard.tags?.join('、') || '暂无' }}</text>
      </view>
      <view v-for="gift in order.giftRequests" :key="gift.id" class="staff-notice">
        <text>赠饮申请 #{{ gift.id }} · {{ gift.reason }} · {{ gift.status === 'PENDING' ? '待老板审核' : gift.status === 'GIFT_APPROVED' ? '已批准' : '已驳回' }}</text>
        <view v-if="permissions.giftApprove && gift.status === 'PENDING'">
          <button class="staff-secondary" :disabled="loading || syncState.stale" @tap="reviewGift(order, gift, true)">批准赠饮</button>
          <button class="staff-secondary" :disabled="loading || syncState.stale" @tap="reviewGift(order, gift, false)">驳回</button>
        </view>
      </view>
      <button v-if="permissions.advance && order.dineModel === 2 && order.orderState === 60 && !order.onlinePaymentPending && !order.tableSettlementPending" class="staff-secondary" :disabled="loading || syncState.stale" @tap="reopenCheckout(order)">撤销待结账，继续点单</button>
      <view v-if="permissions.advance && nextState(order)" class="next-action"
        ><text class="staff-caption">下一步</text
        ><button
          class="staff-primary"
          :disabled="syncState.stale || loading"
          :loading="loading"
          @tap="advance(order)"
        >
          {{ nextLabel(order) }} →
        </button></view
      >
      <view v-if="order.onlinePaymentPending" class="staff-notice"
        >顾客正在进行线上支付，暂不能确认线下到账。</view
      >
      <view v-if="order.preview && !order.onlinePaymentPending && !order.tableSettlementPending" class="settlement"
        ><text class="staff-section-title">本笔订单结账</text
        ><text class="settlement-amount">¥{{ billMoney(order.preview.payableAmount) }}</text
        ><text class="staff-caption">请顾客扫描下方商户收款码</text
        ><template v-if="usableCodes(order).length"
          ><view class="payment-code-switch"
            ><button v-if="usableCodes(order).length > 1" class="staff-plain code-nav" :disabled="order.codeIndex <= 0" @tap="order.codeIndex--">‹</button
            ><image
              :src="usableCodes(order)[order.codeIndex]"
              mode="aspectFit"
              class="payment-code"
              @tap="previewCodes(order)"
              @error="markCodeFailed(order)"
            /><button v-if="usableCodes(order).length > 1" class="staff-plain code-nav" :disabled="order.codeIndex >= usableCodes(order).length - 1" @tap="order.codeIndex++">›</button></view
          ><text v-if="usableCodes(order).length > 1" class="staff-caption">{{ order.codeIndex + 1 }} / {{ usableCodes(order).length }} · 点击图片可放大</text></template
        ><text v-else class="staff-notice">商户收款码未配置或无法加载，请联系门店管理员。</text
        ><text class="staff-caption">核对商户账户实际到账金额与应收金额一致后，再点击下方按钮；金额不一致时请先人工核对。</text
        ><button
          v-if="permissions.settle && order.orderState === 60"
          class="staff-primary"
          :loading="loading"
          :disabled="syncState.stale || loading || !usableCodes(order).length"
          @tap="settle(order)"
        >
          已核对到账，确认结账
        </button></view
      >
    </view>
    <view v-if="!syncState.syncing && !orders.length" class="staff-card staff-empty">{{
      syncState.stale ? '暂未读取到订单，请刷新重试。' : '这桌暂无进行中订单'
    }}</view>
    <text class="policy-note staff-caption"
      >全单取消后，促销抵扣按原来源与期限返还；过期权益不可用。历史来源缺失请联系管理员核对。</text
    >
    <view v-if="exchangeItem" class="exchange-mask"
      ><view class="exchange-panel"
        ><view class="sheet-heading"
          ><text class="staff-section-title">换酒</text
          ><button class="staff-plain" :disabled="loading" @tap="exchangeItem = null">
            取消
          </button></view
        ><text class="staff-caption"
          >将“{{ exchangeItem.item.title }}”整条 {{ exchangeItem.item.number }} 份换成新饮品。</text
        ><text class="field-label">替换饮品</text
        ><picker
          :range="exchangeProductOptions"
          range-key="storeName"
          :value="exchangeProduct ? exchangeProducts.indexOf(exchangeProduct) + 1 : 0"
          :disabled="loading"
          @change="selectExchange"
          ><view class="exchange-picker"
            >{{ exchangeProduct?.storeName || '请选择新商品' }} ⌄</view
          ></picker
        ><picker
          v-if="exchangeProduct"
          :range="exchangePickerOptions"
          range-key="label"
          :value="exchangeSpecIndex + 1"
          :disabled="loading"
          @change="selectExchangeSpec"
          ><view class="exchange-picker"
            >{{ exchangeSku?.label || '请选择替换规格' }} ⌄</view
          ></picker
        ><text class="field-label">换酒原因（必填）</text
        ><textarea
          v-model.trim="exchangeReason"
          :disabled="loading"
          maxlength="200"
          placeholder="选填：换酒原因，便于对账追溯"
        /><text v-if="exchangeSku" class="staff-caption"
          >替换单价 ¥{{ billMoney(exchangeSku.price) }}，最终应收以订单为准。</text
        ><button
          class="staff-primary"
          :disabled="loading || syncState.stale || !exchangeSku?.available || !exchangeReason"
          :loading="loading"
          @tap="confirmExchange"
        >
          确认换酒
        </button></view
      ></view
    >
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import {
  staffServeItem,
  staffTableServingContext,
  staffServeTable,
  staffProductionState,
  staffAdjustItemV2 as staffProductionItemOp,
  staffProductionRedeem,
  staffConfirmOfflinePayment,
  staffDrinkBenefits,
  staffGoods,
  staffTableList,
  staffTableOverview,
  staffSecureWebSocketUrl,
  staffRequestGift,
  staffReviewGift,
  staffTableBillV2 as staffTableBill,
  staffBatchStateIdempotent,
  staffConfirmTableOffline
} from '@/api/staff'
import { productOptions } from '@/utils/product-options'
import { createStaffSync } from '@/utils/staff-sync'
import { resolveImageUrl } from '@/utils/image'
const syncState = ref({ connected: false, syncing: false, stale: true, lastUpdated: 0, error: '' })
const permissions = ref({ create: false, operate: false, settle: false })
const tableId = ref('')
const tableCode = ref('')
const orders = ref([])
const expandedBatchOrderId = ref(null)
const memberBindingOrderId = ref(null)
const tablePayment = ref(null)
const loading = ref(false)
const postWriteSyncing = ref(false)
const pendingServe = ref(null)
const waitingToServeCount = computed(() => orders.value.reduce((total, order) => {
  if (order.dineModel !== 2 || order.orderState >= 60) return total
  return (order.items || []).reduce((count, item) => {
    const quantity = item.production?.waitingToServe
    return item.number > 0 && Number.isInteger(quantity) && quantity > 0 ? count + quantity : count
  }, total)
}, 0))
const pendingItemOp = ref(null)
const exchangeItem = ref(null)
const exchangeProducts = ref([])
const exchangeProduct = ref(null)
const exchangeSpecIndex = ref(-1)
const exchangeReason = ref('')
const exchangeProductOptions = computed(() => [
  { storeName: '请选择新商品' },
  ...exchangeProducts.value
])
const exchangeOptions = computed(() => productOptions(exchangeProduct.value))
const exchangePickerOptions = computed(() => [
  { label: '请选择替换规格' },
  ...exchangeOptions.value
])
const exchangeSku = computed(() => exchangeOptions.value[exchangeSpecIndex.value])
const bill = ref(null)
const billError = ref('')
const showBill = ref(false)
const billMoney = (value) => Number(value || 0).toFixed(2)
// 收款码：后端返回 JSON 数组字符串（多张），兼容历史单张裸 URL；加载失败的码从轮换中剔除
const parseCodes = (raw) => {
  const value = String(raw || '').trim()
  if (!value) return []
  if (value.startsWith('[')) {
    try {
      const parsed = JSON.parse(value)
      if (Array.isArray(parsed)) {
        const codes = parsed.filter((item) => typeof item === 'string' && item.trim())
        if (codes.length) return codes.map(resolveImageUrl)
      }
    } catch {}
  }
  return [resolveImageUrl(value)]
}
const usableCodes = (holder) => (holder?.codes || []).filter((url) => !holder?.failedCodes?.includes(url))
const markCodeFailed = (holder) => {
  const failed = usableCodes(holder)[holder.codeIndex]
  if (failed) holder.failedCodes.push(failed)
  holder.codeIndex = Math.max(0, Math.min(holder.codeIndex, usableCodes(holder).length - 1))
}
const previewCodes = (holder) => {
  const usable = usableCodes(holder)
  if (usable.length) uni.previewImage({ urls: usable, current: usable[holder.codeIndex] })
}
const billEntry = (order) =>
  bill.value?.orders.find((entry) => entry.orderNo === String(order.orderNo))
const billLine = (order, item) =>
  billEntry(order)?.items.find((line) => String(line.id) === String(item.itemId))
let billGeneration = 0
const loadBill = async (isCurrent = () => true, throwOnError = false) => {
  const request = ++billGeneration
  const id = tableId.value
  const credential = uni.getStorageSync?.('staffAccessToken')
  const valid = () => isCurrent() && credential === uni.getStorageSync?.('staffAccessToken')
  try {
    const data = await staffTableBill(id)
    if (request === billGeneration && id === tableId.value && valid()) {
      bill.value = data
      billError.value = ''
    }
  } catch (error) {
    if (request === billGeneration && valid()) {
      bill.value = null
      billError.value = '整桌账单暂不可用'
    }
    if (throwOnError) throw error
  }
}
const nextMap = { 40: [50, '标记已上桌'], 50: [60, '进入待结账'] }
const stateMap = {
  10: '历史待核对',
  20: '待制作',
  30: '制作中',
  40: '已出品',
  50: '已上桌',
  60: '待结账',
  70: '已结账'
}
const stateText = (state) => stateMap[state] || '未知'
const nextState = (order) => order.dineModel === 2 && [10, 40].includes(order.orderState) ? undefined : nextMap[order.orderState]?.[0]
const nextLabel = (order) => nextMap[order.orderState]?.[1]
const canAdjust = (order, item) =>
  (permissions.value.operate || permissions.value.edit || permissions.value.giftRequest || permissions.value.giftApprove || permissions.value.refund) &&
  order.orderState >= 10 && order.orderState < 60 &&
  (item?.batchId ? order.batches?.some(batch => String(batch.batchId) === String(item.batchId) && batch.state >= 20 && batch.state < 60) : order.orderState >= 20)
const requireFresh = () => {
  if (postWriteSyncing.value) { uni.showToast({ title: '正在同步最新订单，请稍候', icon: 'none' }); return false }
  if (pendingItemOp.value) { uni.showToast({ title: '请先核实上次订单调整', icon: 'none' }); return false }
  if (pendingServe.value) { uni.showToast({ title: '请先核实上一次操作', icon: 'none' }); return false }
  if (!syncState.value.stale) return true
  uni.showToast({ title: '数据未更新，请刷新后再操作', icon: 'none' })
  return false
}
const requestId = () => `${Date.now()}-${Math.random().toString(36).slice(2)}`
const addItems = () =>
  uni.navigateTo({ url: `/pages/order/create?tableId=${tableId.value}&mode=add` })
const openTableOperation = () => uni.navigateTo({ url: `/pages/order/table-op?tableId=${tableId.value}&tableCode=${encodeURIComponent(tableCode.value)}` })
const memberBatches = (order) => (order.batches || []).filter(batch => !batch.memberBound && batch.state > 0)
const bindBatchMember = (order, batch) => {
  memberBindingOrderId.value = null
  uni.navigateTo({ url: `/pages/member/find?orderId=${order.orderId}&batchId=${batch.batchId}&expectedVersion=${order.stateVersion}` })
}
const bindMember = (order) =>
  uni.navigateTo({
    url: `/pages/member/find?orderId=${order.orderId}&expectedVersion=${order.stateVersion}`
  })
const readAll = async ({ isCurrent }) => {
  // 单次聚合请求替代原先 10+ 个串行/并发请求（权限、账单、快照、进度、赠饮、结账预览）
  const data = await staffTableOverview(tableId.value)
  if (!isCurrent()) return
  // 刷新按 orderId 复用码序号与失败记录，避免轮询重建把用户正在查看的码重置回第一张
  const prevOrders = new Map(orders.value.map((order) => [order.orderId, order]))
  const carriedState = (holder, codes) => {
    const failedCodes = (holder?.failedCodes || []).filter((url) => codes.includes(url))
    const codeIndex = Math.min(Math.max(holder?.codeIndex || 0, 0), Math.max(0, codes.length - 1))
    return { failedCodes, codeIndex }
  }
  orders.value = (data.orders || []).map((order) => {
    const codes = parseCodes(order.paymentCode)
    return {
      ...order,
      codes,
      ...carriedState(prevOrders.get(order.orderId), codes)
    }
  })
  const prevTable = tablePayment.value
  tablePayment.value = data.tablePayment
    ? { ...data.tablePayment, codes: parseCodes(data.tablePayment.code), ...carriedState(prevTable, parseCodes(data.tablePayment.code)) }
    : null
  permissions.value = data.permissions || permissions.value
  if (data.bill) {
    bill.value = data.bill
    billError.value = ''
  } else {
    // 账单暂不可用（如清台后无活跃会话）不阻断订单刷新，可单独重试
    bill.value = null
    billError.value = '整桌账单暂不可用'
  }
  return { batchIds: orders.value.flatMap(order => (order.items || []).map(item => item.batchId)) }
}
const pendingServeKey = () => `pending-serving:${uni.getStorageSync('staffUserId')}:${tableId.value}`
const clearPendingServe = (pending) => {
  uni.removeStorageSync(`pending-serving:${pending.ownerId}:${pending.tableId}`)
  if (pendingServe.value === pending) pendingServe.value = null
}
const refreshAfterWrite = () => {
  if (postWriteSyncing.value) return
  postWriteSyncing.value = true
  void loadAll().catch(() => {}).finally(() => { postWriteSyncing.value = false })
}
const submitPendingServe = async () => {
  const pending = pendingServe.value
  if (!pending || String(pending.ownerId) !== String(uni.getStorageSync('staffUserId'))) {
    pendingServe.value = null
    uni.showToast({ title: '员工身份已变化，请重新进入', icon: 'none' })
    return
  }
  try {
    if (pending.kind === 'batch') await staffBatchStateIdempotent(pending.orderId, pending.batchId, pending.request)
    else if (pending.kind === 'table') await staffServeTable(pending.tableId, pending.request)
    else await staffServeItem(pending.orderId, pending.request)
    clearPendingServe(pending)
    uni.showToast({ title: pending.kind === 'batch' ? '点单已确认' : '上桌已确认', icon: 'success' })
    refreshAfterWrite()
    return
  } catch (error) {
    if (Number(error?.code) === 409) clearPendingServe(pending)
    uni.showToast({ title: pendingServe.value ? '结果未确认，请重试原请求' : '订单已变化，请刷新核对', icon: 'none' })
  }
  try { await loadAll() } catch {
    uni.showToast({ title: '页面更新失败，请刷新核对', icon: 'none' })
  }
}
const retryPendingServe = async () => {
  if (loading.value || !pendingServe.value) return
  loading.value = true
  try { await submitPendingServe() } finally { loading.value = false }
}
const serveTable = async () => {
  if (loading.value || pendingServe.value || !waitingToServeCount.value || !requireFresh()) return
  const ownerId = uni.getStorageSync('staffUserId')
  const currentTableId = tableId.value
  const expectedQuantity = waitingToServeCount.value
  if (!ownerId || !currentTableId) {
    uni.showToast({ title: '员工身份不完整，请重新登录', icon: 'none' })
    return
  }
  loading.value = true
  try {
    let context
    try {
      context = await staffTableServingContext(currentTableId)
    } catch {
      uni.showToast({ title: '无法读取上桌范围，请刷新后重试', icon: 'none' })
      return
    }
    if (String(ownerId) !== String(uni.getStorageSync('staffUserId')) || currentTableId !== tableId.value) return
    if (!requireFresh()) return
    if (context?.disabledReason || context?.waitingToServe !== expectedQuantity || !context?.businessSessionId) {
      uni.showToast({ title: context?.disabledReason || '待上桌商品已变化，请刷新后核对', icon: 'none' })
      refreshAfterWrite()
      return
    }
    const pending = {
      kind: 'table', ownerId, tableId: currentTableId,
      request: {
        businessSessionId: context.businessSessionId, contextRevision: context.contextRevision, requestId: requestId()
      }
    }
    try { uni.setStorageSync(pendingServeKey(), pending) } catch {
      uni.showToast({ title: '无法保存请求，请重试', icon: 'none' })
      return
    }
    pendingServe.value = pending
    await submitPendingServe()
  } finally { loading.value = false }
}
const reopenCheckout = async (order) => {
  if (loading.value || !requireFresh()) return
  loading.value = true
  try { await staffProductionState(order.orderId, { targetState: 50, expectedVersion: order.stateVersion, requestId: requestId() }); refreshAfterWrite() }
  finally { loading.value = false }
}
const advance = async (order) => {
  if (loading.value || !requireFresh()) return
  loading.value = true
  try {
    await staffProductionState(order.orderId, {
      targetState: nextState(order),
      expectedVersion: order.stateVersion,
      requestId: requestId()
    })
    refreshAfterWrite()
    uni.showToast({ title: '操作成功', icon: 'success' })
  } finally {
    loading.value = false
  }
}
const settleWholeTable = async () => {
  if (loading.value || !requireFresh() || !usableCodes(tablePayment.value).length) return
  const preview = tablePayment.value.preview
  if (loading.value || !requireFresh()) return
  loading.value = true
  try {
    await staffConfirmTableOffline(tableId.value, { requestId: requestId(), expectedVersions: Object.fromEntries(preview.orders.map(order => [order.id, order.expectedVersion])) })
    refreshAfterWrite()
    uni.showToast({ title: '整桌已结清', icon: 'success' })
  } finally { loading.value = false }
}
const settle = async (order) => {
  if (loading.value || !requireFresh()) return
  if (!usableCodes(order).length) return
  loading.value = true
  try {
    await staffConfirmOfflinePayment(order.orderId, {
      expectedVersion: order.stateVersion,
      requestId: requestId()
    })
    refreshAfterWrite()
    uni.showToast({ title: '已确认到账', icon: 'success' })
  } finally {
    loading.value = false
  }
}
const askReason = (title, it) =>
  new Promise((resolve) =>
    uni.showModal({
      title: `${title}：${it.title}`,
      editable: true,
      placeholderText: '请输入内容',
      success: ({ confirm, content }) =>
        resolve(confirm && content && content.trim() ? content.trim() : null),
      fail: () => resolve(null)
    })
  )
const runItemOp = async (order, item, op, extra = {}) => {
  if (loading.value || !requireFresh()) return false
  const ownerId = uni.getStorageSync('staffUserId')
  if (!ownerId || !tableId.value) {
    uni.showToast({ title: '员工或桌台信息不完整，请重新进入', icon: 'none' })
    return false
  }
  const pending = { ownerId, tableId: tableId.value, orderId: order.orderId, request: {
    itemId: item.itemId, op, reason: extra.reason, expectedVersion: order.stateVersion,
    expectedTableId: Number(tableId.value), requestId: requestId(), ...extra
  } }
  try { uni.setStorageSync(itemOpKey(ownerId), pending) } catch {
    uni.showToast({ title: '无法保存调整请求，请重试', icon: 'none' })
    return false
  }
  pendingItemOp.value = pending
  loading.value = true
  try {
    return await submitItemOp()
  } finally { loading.value = false }
}
const itemOpKey = (ownerId = uni.getStorageSync('staffUserId')) => `pending-item-op:${ownerId}:${tableId.value}`
const submitItemOp = async () => {
  const pending = pendingItemOp.value
  const identity = uni.getStorageSync('staffAccessToken')
  if (!pending || String(pending.ownerId) !== String(uni.getStorageSync('staffUserId'))) return false
  const current = () => identity === uni.getStorageSync('staffAccessToken') && String(pending.ownerId) === String(uni.getStorageSync('staffUserId'))
  try {
    await staffProductionItemOp(pending.orderId, pending.request)
    if (!current()) return false
    uni.removeStorageSync(itemOpKey(pending.ownerId))
    pendingItemOp.value = null
    refreshAfterWrite()
    uni.showToast({ title: '操作成功', icon: 'success' })
    return true
  } catch (error) {
    if (!current()) return false
    if (Number(error?.code) === 409 || Number(error?.code) === 400) {
      uni.removeStorageSync(itemOpKey(pending.ownerId))
      pendingItemOp.value = null
    }
    try { await loadAll() } catch {}
    uni.showToast({ title: pendingItemOp.value ? '调整结果待核实，请重试原请求' : '订单已变化，请刷新核对', icon: 'none' })
    return false
  }
}
const retryItemOp = async () => {
  if (loading.value || !pendingItemOp.value) return
  loading.value = true
  try { if (await submitItemOp()) exchangeItem.value = null } finally { loading.value = false }
}
const refund = async (order, it) => {
  await runItemOp(order, it, 'REFUND')
}
const gift = async (order, it) => {
  await runItemOp(order, it, 'GIFT')
}
const requestGift = async (order, item) => {
  if (loading.value || !requireFresh()) return
  loading.value = true
  try {
    await staffRequestGift(order.orderId, { itemId: item.itemId, requestId: requestId() })
    await loadAll()
    uni.showToast({ title: '已提交待审核', icon: 'none' })
  } finally { loading.value = false }
}
const reviewGift = async (order, gift, approved) => {
  if (loading.value || !requireFresh()) return
  loading.value = true
  try {
    await staffReviewGift(order.orderId, gift.id, { approved })
    await loadAll()
  } finally { loading.value = false }
}
const redeemDrink = async (order, it) => {
  if (loading.value || !requireFresh()) return
  const benefits = await staffDrinkBenefits(order.orderId, it.itemId)
  if (!benefits?.length) return uni.showToast({ title: '该商品无可用会员赠饮权益', icon: 'none' })
  const { tapIndex } = await new Promise((resolve) =>
    uni.showActionSheet({
      itemList: benefits.map((item) => item.name),
      success: resolve,
      fail: () => resolve({ tapIndex: -1 })
    })
  )
  if (tapIndex < 0 || !requireFresh()) return
  loading.value = true
  try {
    await staffProductionRedeem(order.orderId, {
      itemId: it.itemId,
      configId: benefits[tapIndex].id,
      requestId: requestId()
    })
    await loadAll()
    uni.showToast({ title: '核销成功', icon: 'success' })
  } finally {
    loading.value = false
  }
}
const exchange = async (order, item) => {
  // 打开换酒面板不要求最新数据；确认换酒时仍走 requireFresh 与服务端版本校验
  if (loading.value) return
  const identity = uni.getStorageSync('staffAccessToken')
  loading.value = true
  try {
    const tables = await staffTableList()
    const table = tables.find((value) => value.tableId === Number(tableId.value))
    if (!table) return uni.showToast({ title: '桌台不存在', icon: 'none' })
    exchangeProducts.value = ((await staffGoods(table.shopId)) || []).flatMap(
      (category) => category.goodsList || []
    )
    if (identity !== uni.getStorageSync('staffAccessToken')) return
    exchangeProduct.value = null
    exchangeSpecIndex.value = -1
    exchangeReason.value = ''
    exchangeItem.value = { order, item, identity }
  } finally {
    loading.value = false
  }
}
const selectExchange = async ({ detail }) => {
  if (loading.value) return
  exchangeProduct.value = exchangeProducts.value[Number(detail.value) - 1] || null
  exchangeSpecIndex.value = exchangeOptions.value.length === 1 ? 0 : -1
}
const selectExchangeSpec = ({ detail }) => {
  if (!loading.value) exchangeSpecIndex.value = Number(detail.value) - 1
}
const confirmExchange = async () => {
  if (loading.value) return
  const current = exchangeItem.value
  if (current && current.identity !== uni.getStorageSync('staffAccessToken')) return
  const product = exchangeProduct.value,
    sku = exchangeSku.value,
    reason = exchangeReason.value.trim()
  if (!current || !product || !sku?.available)
    return uni.showToast({ title: '请选择可售替换规格', icon: 'none' })
  if (sku.stock !== null && current.item.number > sku.stock)
    return uni.showToast({ title: '该规格库存不足', icon: 'none' })
  if (
    !(await runItemOp(current.order, current.item, 'EXCHANGE', {
      ...(reason ? { reason } : {}),
      newProductId: product.id,
      newSpec: sku.spec.replace(/,/g, '|')
    }))
  )
    return
  exchangeItem.value = null
}
const remark = async (order, it) => {
  const identity = uni.getStorageSync('staffAccessToken')
  const text = await askReason('备注', it)
  if (text && identity === uni.getStorageSync('staffAccessToken')) await runItemOp(order, it, 'REMARK', { reason: text, remark: text })
}
const itemActions = async (order, item) => {
  // 打开调整菜单不要求最新数据；每项操作执行前仍走 requireFresh 与服务端版本校验
  if (loading.value || !canAdjust(order, item)) return
  const identity = uni.getStorageSync('staffAccessToken')
  const actions = [
    { label: '修改备注', run: remark, allowed: permissions.value.operate || permissions.value.edit },
    { label: '换酒（整条明细）', run: exchange, allowed: permissions.value.operate || permissions.value.edit },
    { label: '批准赠饮', run: gift, allowed: permissions.value.operate || permissions.value.giftApprove },
    { label: '申请赠饮', run: requestGift, allowed: permissions.value.giftRequest },
    { label: '会员权益赠饮', run: redeemDrink, allowed: permissions.value.operate },
    { label: '退菜（整条明细）', run: refund, allowed: permissions.value.operate || permissions.value.refund }
  ].filter((action) => action.allowed)
  const { tapIndex } = await new Promise((resolve) =>
    uni.showActionSheet({
      itemList: actions.map((action) => action.label),
      success: resolve,
      fail: () => resolve({ tapIndex: -1 })
    })
  )
  if (!actions[tapIndex] || loading.value || !canAdjust(order, item) || identity !== uni.getStorageSync('staffAccessToken')) return
  await actions[tapIndex].run(order, item)
}
const sync = createStaffSync({
  url: staffSecureWebSocketUrl,
  load: readAll,
  onState: (value) => {
    syncState.value = value
  },
  onIdentityChange: () => {
    pendingServe.value = null
    pendingItemOp.value = null
    orders.value = []
    bill.value = null
    billGeneration++
    permissions.value = { create: false, operate: false, settle: false }
    exchangeItem.value = null
  }
})
const loadAll = () => sync.refresh()
const manualRefreshing = ref(false)
const manualRefresh = async () => {
  if (manualRefreshing.value || loading.value) return
  manualRefreshing.value = true
  const credential = uni.getStorageSync('staffAccessToken')
  try {
    await loadAll()
    if (credential !== uni.getStorageSync('staffAccessToken')) return
    uni.showToast({ title: syncState.value.error || '已更新', icon: 'none' })
  } finally { manualRefreshing.value = false }
}
onLoad((option) => {
  tableId.value = option.tableId
  tableCode.value = option.tableCode || ''
  pendingServe.value = uni.getStorageSync(pendingServeKey()) || null
  pendingItemOp.value = uni.getStorageSync(itemOpKey()) || null
  sync.start()
})
onShow(() => {
  if (tableId.value) pendingItemOp.value = uni.getStorageSync(itemOpKey()) || null
  if (tableId.value) pendingServe.value = uni.getStorageSync(pendingServeKey()) || null
  if (tableId.value) sync.start()
})
const stopSync = () => {
  billGeneration++
  sync.stop()
}
onHide(stopSync)
onUnload(stopSync)
</script>

<style lang="scss" scoped>
.order-detail {
  padding-bottom: 48rpx;
}
.detail-header,
.bill-title,
.order-head,
.order-context,
.item-top,
.sheet-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20rpx;
}
.detail-header > view {
  min-width: 0;
}
.detail-header > button {
  flex-shrink: 0;
  padding: 0 22rpx;
}
.header-label {
  color: var(--gothic-text-secondary);
  font-size: 28rpx;
  font-weight: 400;
}
.detail-header .staff-caption {
  margin-top: 10rpx;
}
.sync-status {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  margin: 18rpx 0;
  color: var(--gothic-text-secondary);
  font-size: 22rpx;
}
.sync-status button {
  min-height: max(72rpx, 44px);
  flex-shrink: 0;
}
.bill-card {
  padding: 28rpx;
}
.bill-amounts {
  display: grid;
  grid-template-columns: 1fr 1fr;
  margin: 26rpx 0 16rpx;
}
.bill-amounts > view:last-child {
  border-left: 1rpx solid var(--gothic-border-light);
  padding-left: 32rpx;
}
.bill-unpaid {
  display: block;
  margin-top: 8rpx;
  color: var(--staff-primary);
  font-size: 48rpx;
  font-weight: 700;
}
.bill-paid {
  display: block;
  margin-top: 16rpx;
  font-size: 32rpx;
  font-weight: 600;
}
.staff-page .bill-toggle {
  width: 100%;
  justify-content: space-between;
  margin-top: 16rpx;
  border-top: 1rpx solid var(--gothic-border-light);
  border-radius: 0;
  font-size: 24rpx;
  padding: 20rpx 0 0;
}
.bill-lines {
  margin-top: 24rpx;
}
.bill-entry {
  display: flex;
  flex-direction: column;
  gap: 10rpx;
  padding: 24rpx 0;
  border-bottom: 1rpx solid var(--gothic-border-light);
}
.entry-title {
  font-size: 26rpx;
  font-weight: 600;
}
.order-card {
  padding: 26rpx;
  margin-bottom: 24rpx;
}
.order-head {
  align-items: flex-start;
}
.order-number {
  min-width: 0;
  color: var(--gothic-text-secondary);
  font-size: 23rpx;
  overflow-wrap: anywhere;
  line-height: 1.6;
}
.badge-warn {
  color: var(--gothic-warning);
  background: var(--staff-warning-bg);
}
.order-context {
  margin: 10rpx 0;
}
.order-context button {
  min-height: max(76rpx, 44px);
  padding: 0;
  font-size: 24rpx;
}
.item {
  padding: 24rpx 0;
  border-top: 1rpx solid var(--gothic-border-light);
}
.item-top {
  align-items: flex-start;
  gap: 12rpx;
}
.item-main {
  min-width: 0;
  flex: 1;
}
.item-name {
  display: block;
  margin-bottom: 8rpx;
  font-size: 30rpx;
  line-height: 1.5;
  font-weight: 600;
}
.item-count {
  margin-left: 12rpx;
  color: var(--staff-primary);
}
.staff-page .item-menu {
  min-height: max(88rpx, 44px);
  min-width: 112rpx;
  padding: 0 8rpx;
  flex-shrink: 0;
  font-size: 24rpx;
}
.item--refunded {
  opacity: 0.6;
}
.production-counts {
  display: flex;
  flex-wrap: wrap;
  gap: 10rpx;
  margin-top: 16rpx;
}
.production-counts text {
  padding: 8rpx 12rpx;
  border-radius: 8rpx;
  color: var(--gothic-text-secondary);
  background: var(--gothic-card-sub-bg);
  font-size: 21rpx;
}
.special-remark {
  display: block;
  padding: 16rpx 20rpx;
  margin: 16rpx 0;
  border-left: 5rpx solid var(--gothic-warning);
  border-radius: 8rpx;
  background: var(--staff-warning-bg);
  color: var(--gothic-text);
  font-size: 28rpx;
  font-weight: 600;
  line-height: 1.6;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.remark-heading {
  display: block;
  margin-bottom: 8rpx;
  color: var(--gothic-warning);
  font-size: 23rpx;
}
.next-action {
  display: flex;
  flex-direction: column;
  gap: 12rpx;
  padding-top: 24rpx;
  border-top: 1rpx solid var(--gothic-border-light);
}
.settlement {
  display: flex;
  flex-direction: column;
  gap: 18rpx;
  margin-top: 20rpx;
  padding: 28rpx 22rpx;
  border-radius: 20rpx;
  background: var(--gothic-card-sub-bg);
  text-align: center;
}
.settlement-amount {
  font-size: 52rpx;
  font-weight: 700;
  color: var(--staff-primary);
}
.payment-code {
  width: 100%;
  max-width: 400rpx;
  height: 400rpx;
  align-self: center;
  background: white;
}
.payment-code-switch {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16rpx;
}
.code-nav {
  min-width: max(72rpx, 44px);
  padding: 0;
  flex-shrink: 0;
}
.policy-note {
  margin-top: 28rpx;
  font-size: 21rpx;
}
.exchange-mask {
  position: fixed;
  inset: 0;
  z-index: 30;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  background: rgba(20, 30, 25, 0.5);
}
.exchange-panel {
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 22rpx;
  width: 100%;
  max-width: 680px;
  max-height: 90vh;
  overflow-y: auto;
  padding: 24rpx 28rpx calc(28rpx + env(safe-area-inset-bottom));
  border-radius: 32rpx 32rpx 0 0;
  background: var(--gothic-card-bg);
}
.exchange-picker {
  padding: 24rpx;
  min-height: max(96rpx, 44px);
  border: 1rpx solid var(--gothic-border);
  border-radius: 16rpx;
  font-size: 28rpx;
}
.field-label {
  font-size: 26rpx;
  font-weight: 600;
}
.exchange-panel textarea {
  box-sizing: border-box;
  width: 100%;
  min-height: 144rpx;
  padding: 20rpx;
  border-radius: 16rpx;
  background: var(--gothic-card-sub-bg);
  font-size: 26rpx;
  line-height: 1.5;
}
@media (min-width: 768px) {
  .bill-card {
    max-width: 900px;
  }
  .order-card {
    max-width: 900px;
  }
}
</style>
