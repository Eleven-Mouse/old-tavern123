<template>
  <layout>
    <uv-navbar :fixed="false" title="确认订单" left-arrow @leftClick="$onClickLeft" />
    <view class="dine-page">
      <view class="dine-card">
        <text class="tavern-kicker">YOUR ORDER · 确认本次点单</text>
        <text class="dine-card__title">{{ tableTitle }}</text>
        <text class="dine-card__tip">提交后由店员确认；上桌后可在订单详情选择支付方式。</text>
      </view>
      <view class="dine-card">
        <view v-for="(item, index) in cart" :key="`${item.id}-${index}`" class="dine-item">
          <view>
            <text class="dine-item__name">{{ item.name }}</text>
            <text class="dine-item__spec">{{ item.valueStr }}<text v-if="item.itemRemark"> · {{ item.itemRemark }}</text></text>
          </view>
          <text>x{{ item.number }}  ￥{{ (item.price * item.number).toFixed(2) }}</text>
        </view>
        <view class="dine-total">合计 ￥{{ total }}</view>
		<view v-if="coupon.id" class="dine-discount">会员券 -￥{{ coupon.value }}</view>
		<view v-if="benefitPreview" class="dine-discount">会员折扣 -￥{{ benefitPreview.discountAmount }} · 赠送额度 -￥{{ benefitPreview.giftAmount }}</view>
		<view class="dine-payable">预估应付 ￥{{ payable }}</view>
        <text class="dine-card__tip dine-estimate">优惠及最终应付以结账核对为准。</text>
      </view>
	  <view v-if="isLogin" class="dine-card dine-coupon" @tap="chooseCoupon">
		<text>会员优惠券</text>
		<text v-if="coupon.id" class="dine-coupon__value">{{ coupon.title }} -￥{{ coupon.value }}</text>
		<text v-else class="dine-card__tip">选择优惠券（可选）</text>
	  </view>
      <view v-if="isLogin" class="dine-card">
        <view class="dine-coupon"><text>使用赠送额度（可选）</text><switch :checked="useGift" :disabled="submitting || pending" @change="changeGift" /></view>
        <text v-if="benefitPreview" class="dine-card__tip">可用 ￥{{ benefitPreview.availableGiftAmount }}，本次抵扣 ￥{{ benefitPreview.giftAmount }}。无手机号也可使用。</text>
        <text v-if="previewError" class="dine-card__tip" @tap="loadBenefitPreview">{{ previewError }}，点击重试</text>
      </view>
      <text v-if="pending" class="dine-card__tip">订单尚未确认送达门店。重试将提交原订单，后来新增的商品会保留在购物车。</text>
      <button class="dine-submit" type="primary" :loading="submitting" :disabled="submitting" @tap="submit">{{ pending ? '重试待提交订单' : '提交订单' }}</button>
    </view>
  </layout>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow, onUnload } from '@dcloudio/uni-app'
import { storeToRefs } from 'pinia'
import { useMainStore } from '@/store/store'
import { createRequestId, isNetworkError, submitDineOrder, hasPendingDineOrder } from '@/utils/dine-order'
import { ensureCartItemIds, dineCartKey } from '@/utils/cart'
import { dineOrderBenefitPreview } from '@/api/order'

const main = useMainStore()
const { tableInfo, isLogin, mycoupon } = storeToRefs(main)
const cart = ref([])
const submitting = ref(false)
const pending = ref(false)
const useGift = ref(false)
const benefitPreview = ref(null)
const previewError = ref('')
let previewVersion = 0
let cartContext = ''
const refreshSubmission = () => {
  cartContext = dineCartKey(main)
  if (!cartContext) { cart.value = []; pending.value = false; return }
  cart.value = ensureCartItemIds(uni.getStorageSync(dineCartKey(main)) || [])
  uni.setStorageSync(dineCartKey(main), JSON.parse(JSON.stringify(cart.value)))
  pending.value = hasPendingDineOrder(tableInfo.value.tableId, tableInfo.value.sessionToken)
  if (pending.value) {
    const original = (uni.getStorageSync('dine-order-pending-requests') || []).find(entry => String((entry.payload || entry).tableId) === String(tableInfo.value.tableId) && (entry.payload || entry).tableSessionToken === tableInfo.value.sessionToken)
    useGift.value = Boolean((original?.payload || original)?.useGift)
  }
}
uni.$on('dineOrderSubmitted', refreshSubmission)
onUnload(() => { previewVersion += 1; uni.$off('dineOrderSubmitted', refreshSubmission) })
const total = computed(() => cart.value.reduce((sum, item) => sum + item.number * item.price, 0).toFixed(2))
const tableTitle = computed(() => `桌台 ${tableInfo.value.tableCode || ''}${tableInfo.value.areaName ? ` · ${tableInfo.value.areaName}` : ''}`)
const coupon = computed(() => mycoupon.value || {})
const payable = computed(() => benefitPreview.value ? Number(benefitPreview.value.payableAmount).toFixed(2) : Math.max(0, Number(total.value) - Number(coupon.value.value || 0)).toFixed(2))
const orderPayload = () => ({
  orderType: 'desk', shopId: String(tableInfo.value.shopId), tableId: tableInfo.value.tableId,
  tableSessionToken: tableInfo.value.sessionToken, requestId: createRequestId(), gettime: 0, remark: '',
  productId: cart.value.map(item => String(item.id)),
  spec: cart.value.map(item => (item.valueStr || '').replace(/,/g, '|')),
  number: cart.value.map(item => String(item.number)), itemRemark: cart.value.map(item => item.itemRemark || ''),
  couponId: coupon.value.id ? String(coupon.value.id) : '', useGift: useGift.value
})
const loadBenefitPreview = async () => {
  const version = ++previewVersion, memberId = main.member?.id
  benefitPreview.value = null; previewError.value = ''
  if (!isLogin.value || !cart.value.length || !tableInfo.value.sessionToken || pending.value) return
  try {
    const result = await dineOrderBenefitPreview(orderPayload())
    if (version === previewVersion && memberId === main.member?.id) benefitPreview.value = result
  } catch (error) {
    if (version === previewVersion) previewError.value = '优惠预估暂不可用'
  }
}
const changeGift = event => { useGift.value = !!event.detail.value; loadBenefitPreview() }

onLoad(() => {
  refreshSubmission()
  if (!tableInfo.value.tableId || !tableInfo.value.sessionToken || !cart.value.length) {
    uni.showToast({ title: '桌台或购物车信息无效', icon: 'none' })
    setTimeout(() => uni.navigateBack(), 800)
    return
  }
})

onShow(() => {
  refreshSubmission()
  if (coupon.value.id && Number(coupon.value.least) > Number(total.value)) main.DEL_COUPON()
  loadBenefitPreview()
})

const chooseCoupon = () => {
  uni.navigateTo({
    url: `/pages-checkout/packages/index?amount=${total.value}&coupon_id=${coupon.value.id || 0}&shop_id=${tableInfo.value.shopId}&type=0`
  })
}

const submit = async () => {
  if (submitting.value || !cart.value.length || !tableInfo.value.tableId || !tableInfo.value.sessionToken) return
  if (!cartContext || cartContext !== dineCartKey(main)) {
    refreshSubmission()
    uni.showToast({ title: '桌台或账号已变化，请重新确认购物车', icon: 'none' })
    return
  }
  const data = orderPayload()
  submitting.value = true
  try {
    await submitDineOrder({ channel: isLogin.value ? 'member' : 'guest', payload: data })
	refreshSubmission()
	main.DEL_COUPON()
    uni.showToast({ title: '下单成功，请耐心等待出品', icon: 'success' })
    setTimeout(() => uni.switchTab({ url: '/pages/order/order' }), 800)
  } catch (error) {
    if (isNetworkError(error)) {
      pending.value = true
      uni.showToast({ title: '尚未确认送达，恢复网络后重试原订单', icon: 'none' })
    }
  } finally {
    submitting.value = false
  }
}
</script>

<style lang="scss" scoped>
.dine-page { min-height: 100vh; padding: 24rpx; color: $text-color-base; background: $bg-page; }
.dine-card { margin-bottom: 20rpx; padding: 28rpx; border: 1rpx solid $border-color; border-radius: $border-radius-sm; background: $bg-color; }
.dine-card__title, .dine-item__name { display: block; font-size: 30rpx; font-weight: 600; }
.dine-card__tip, .dine-item__spec { display: block; margin-top: 12rpx; color: $text-color-assist; font-size: 24rpx; }
.dine-item { display: flex; justify-content: space-between; padding: 20rpx 0; border-bottom: 1rpx solid $border-color; font-size: 26rpx; }
.dine-total, .dine-discount, .dine-payable { padding-top: 16rpx; text-align: right; font-size: 28rpx; }
.dine-total { padding-top: 24rpx; }
.dine-discount { color: $color-primary; }
.dine-payable { font-size: 32rpx; font-weight: 600; }
.dine-submit { display: flex; align-items: center; justify-content: center; line-height: normal; margin-top: 36rpx; color: $color-on-primary; background: $color-primary; }
.dine-coupon { display: flex; align-items: center; justify-content: space-between; }
.dine-coupon__value { color: $color-primary; font-size: 26rpx; }
.dine-card { border-radius: 14rpx; }
.dine-card:first-child { border-top: 3rpx solid $color-primary; background: linear-gradient(140deg, #33251E, $bg-color); }
.dine-card__title { font-family: $font-heading; font-size: 38rpx; margin-top: 18rpx; }
.dine-item { align-items: flex-start; gap: 24rpx; line-height: 1.7; }
.dine-item > view { flex: 1; min-width: 0; }
.dine-item > text { flex-shrink: 0; }
.dine-estimate { text-align: right; }
.dine-page { padding-bottom: 180rpx; }
.dine-submit { position: fixed; bottom: calc(24rpx + env(safe-area-inset-bottom)); left: 24rpx; right: 24rpx; z-index: 20; min-height: 48px; border-radius: 10rpx; box-shadow: 0 0 0 20rpx $bg-page; }
</style>
