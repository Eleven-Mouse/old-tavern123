<template>
	<uv-navbar
	  :fixed="false"
	  :title="title"
	  left-arrow
	  @leftClick="$onClickLeft"
	/>
	<view class="container order-detail-page">
		<view v-if="detailError" class="text-color-assist" @tap="backgroundDetail">{{ detailError }}，点击重试</view>
		<view class="order-detail-page__body">
			<view class="order-detail-list">
				<view class="order-detail-section">
					<!-- store info begin -->
					<list-cell :hover="false">
						<view class="w-100 d-flex align-items-center">
							<view class="d-flex flex-column w-60">
								<view class="w-100 font-size-lg text-color-base text-truncate">{{ order.shop.name }}</view>
							</view>
							<view class="d-flex justify-content-end align-items-center w-40">
								<view class="iconfont-yshop icon-mobile order-detail-page__shop-icon" @click="makePhoneCall(order.shop)"></view>
								<view class="iconfont-yshop icon-location order-detail-page__shop-icon order-detail-page__shop-icon--last" @click="openLocation(order.shop)"></view>
							</view>
						</view>
					</list-cell>
					<!-- store info end -->
					<list-cell :hover="false" padding="50rpx 30rpx">
						<view class="w-100 d-flex flex-column">
							<view class="d-flex align-items-center just-content-center">
								<view class="order-detail-hero" v-if="!isDine">
									<view class="order-detail-hero__label">取餐号</view>
									<view class="order-detail-hero__num">{{ order.paid == 1 ? order.numberId : '--' }}</view>
								</view>
								<view class="order-detail-hero" v-else>
									<view class="order-detail-hero__label">当前状态</view>
									<view class="order-detail-hero__state">{{ order.orderStateTitle }}</view>
								</view>
							</view>
							<!-- steps begin -->
							<view class="d-flex just-content-center" v-if="!isDine">
								<view class="order-detail-steps d-flex flex-column w-80">
									<view class="order-detail-steps__icons">
										<view class="order-detail-steps__icon-item">
											<view class="iconfont-yshop icon-lamp"></view>
										</view>
										<view class="order-detail-steps__icon-item">
											<view class="iconfont-yshop icon-daojishi" v-if="{active: order.paid == 1 && order.status == 0}"></view>
											<view class="iconfont-yshop icon-daojishi order-detail-steps__icon--inactive" v-else></view>
										</view>
										<view class="order-detail-steps__icon-item" v-if="order.orderType == 'takeout'">
											<view class="iconfont-yshop icon-takeout" v-if="order.status == 1"></view>
											<view class="iconfont-yshop icon-takeout order-detail-steps__icon--inactive" v-else></view>
										</view>
										<view class="order-detail-steps__icon-item">
											<view class="iconfont-yshop icon-doorbell" v-if="order.status >= 2"></view>
											<view class="iconfont-yshop icon-doorbell order-detail-steps__icon--inactive" v-else></view>
										</view>
									</view>
									<view class="order-detail-steps__labels">
										<view class="order-detail-steps__label order-detail-steps__label--active">
											<view class="order-detail-steps__line order-detail-steps__line--transparent"></view>
											<view class="order-detail-steps__text">已下单</view>
											<view class="order-detail-steps__line"></view>
										</view>
										<view class="order-detail-steps__label" :class="{'order-detail-steps__label--active': order.paid == 1}">
											<view class="order-detail-steps__line"></view>
											<view class="order-detail-steps__text">制作中</view>
											<view class="order-detail-steps__line"></view>
										</view>
										<view class="order-detail-steps__label" :class="{'order-detail-steps__label--active': order.status == 1}" v-if="order.orderType == 'takeout'">
											<view class="order-detail-steps__line"></view>
											<view class="order-detail-steps__text">配送中</view>
											<view class="order-detail-steps__line order-detail-steps__line--transparent"></view>
										</view>
										<view class="order-detail-steps__label" :class="{'order-detail-steps__label--active': order.status >= 2}">
											<view class="order-detail-steps__line"></view>
											<view class="order-detail-steps__text">
												{{ order.orderType == 'takeout' ? '已送达' : '请取餐' }}
											</view>
											<view class="order-detail-steps__line order-detail-steps__line--transparent"></view>
										</view>
									</view>
								</view>
							</view>
							<!-- steps end -->
							<!-- dine steps begin -->
							<view class="d-flex just-content-center" v-if="isDine">
								<view class="order-detail-steps d-flex flex-column w-80">
									<view class="order-detail-steps__labels">
										<view
											class="order-detail-steps__label"
											:class="{'order-detail-steps__label--active': order.orderState >= threshold}"
											v-for="(threshold, i) in dineStepThresholds"
											:key="i"
										>
											<view class="order-detail-steps__line" :class="{'order-detail-steps__line--transparent': i == 0}"></view>
											<view class="order-detail-steps__text">{{ dineStepLabels[i] }}</view>
											<view class="order-detail-steps__line" :class="{'order-detail-steps__line--transparent': i == dineStepThresholds.length - 1}"></view>
										</view>
									</view>
								</view>
							</view>
							<!-- dine steps end -->
						<view v-if="isDine && order.paid === 1 && !guestMode" class="order-detail-settlement-tip"><view>到账后可查看是否获得抽奖机会。</view><button @tap="openLottery">查看抽奖记录</button></view>
						<view v-if="isDine && groupedCheckout" class="order-detail-settlement-tip"><view>本笔订单已计入整桌结算，请在本桌账单查看付款进度。</view><button @tap="openTableBill">查看本桌账单</button></view>
						<view v-if="isDine && !groupedCheckout && order.orderState === 50" class="order-detail-settlement-tip">
							<view class="order-detail-settlement-tip__title">请选择支付方式</view>
							<view class="dine-payment-actions">
								<button :disabled="paying || checkoutPayable == null" @tap="requestOffline">线下支付 · 呼叫服务员</button>
								<button v-if="canWechatPay" :disabled="paying || checkoutPayable == null" @tap="startOnline('weixin')">微信支付</button>
								<button v-if="canAlipay" :disabled="paying || checkoutPayable == null" @tap="startOnline('alipay')">支付宝支付</button>
							</view>
						</view>
						<view v-if="isDine && !groupedCheckout && order.orderState === 60" class="order-detail-settlement-tip">
							<view class="order-detail-settlement-tip__title">{{ onlinePending ? '等待线上支付结果' : '已呼叫服务员' }}</view>
							<view>{{ onlinePending ? '请以订单状态为准，支付回调确认后将自动结账。' : '服务员将展示商户收款码；实际到账后会确认结账。' }}</view>
							<button v-if="onlinePending && canRetryOnline" :disabled="paying" @tap="startOnline(pendingPayType)">重新发起{{ pendingPayType === 'weixin' ? '微信' : '支付宝' }}支付</button>
							<button v-if="onlinePending" :disabled="paying" @tap="reconcilePayment(false)">查询支付结果</button>
							<button v-if="onlinePending" :disabled="paying" @tap="reconcilePayment(true)">关闭线上支付并呼叫服务员</button>
						</view>
							<view v-if="!isDine && order.status==0 && order.paid > 0" class="order-detail-waiting-tip">
								您前面还有 <text class="order-detail-waiting-tip__num">{{order.preNum}}</text> 单待制作
							</view>
							<!-- goods begin -->
							<view class="w-100 d-flex flex-column mt-30 order-detail-page__goods-preview">
								<view class="order-detail-goods-row" v-for="(good, index) in order.products" :key="good.id || `${good.title}-${index}`">
									<view class="d-flex flex-column w-60 overflow-hidden">
										<view class="font-size-lg text-color-base mb-10 text-truncate">{{ good.title }}</view>
										<view class="font-size-sm text-color-assist text-truncate">{{ good.spec }}</view>
									</view>
									<view class="d-flex w-40 align-items-center justify-content-between pl-30">
										<view class="font-size-base text-color-assist">x{{ good.number }}</view>
										<view class="font-size-base text-color-base font-weight-bold">￥{{ good.price }}</view>
									</view>
								</view>
							</view>
							<!-- goods end -->
						</view>
					</list-cell>
				</view>
				<view class="order-detail-section">
					<!-- goods begin -->
					<list-cell :hover="false" padding="30rpx 30rpx">
						<view class="w-100 d-flex flex-column position-relative">
							<view class="order-detail-card-title">商品清单</view>
							<view class="order-detail-goods-row" v-for="(good, index) in order.cartInfo" :key="good.id || `${good.title}-${index}`">
								<table-item-thumbnail v-if="good.id" :item-id="good.id" :image="good.image || ''" :member="!guestMode" class="order-detail-page__thumb" />
								<view class="d-flex flex-column flex-1 overflow-hidden">
									<view class="font-size-lg text-color-base mb-10 text-truncate">{{ good.title }}</view>
									<view class="font-size-sm text-color-assist text-truncate">{{ good.spec }}</view>
									<view class="font-size-sm text-color-assist text-truncate" v-if="good.cartInfo">备注：{{ good.cartInfo }}</view>
								</view>
								<view class="d-flex align-items-center justify-content-end pl-30 order-detail-goods-row__right">
									<view class="font-size-base text-color-assist mr-20">x{{ good.number }}</view>
									<view class="font-size-base text-color-base font-weight-bold">￥{{ good.price }}</view>
								</view>
							</view>
						</view>
					</list-cell>
					<!-- goods end -->
					<!-- payment and amount begin -->
					<list-cell :hover="false" padding="40rpx 30rpx">
						<view class="w-100 d-flex flex-column">
							<view class="order-detail-card-title">费用明细</view>
							<view class="order-detail-pay-cell">
								<view>支付方式</view>
								<view class="font-weight-bold">{{ isDine ? dinePayTypeLabel : order.statusDto.payType }}</view>
							</view>
							<view class="order-detail-pay-cell" v-if="order.orderType == 'takeout'">
								<view>配送费</view>
								<view class="font-weight-bold">￥{{ order.payPostage }}</view>
							</view>
							<view class="order-detail-pay-cell">
								<view>订单金额</view>
								<view class="font-weight-bold">￥{{ order.totalPrice }}</view>
							</view>
							<view class="order-detail-pay-cell">
								<view>优惠金额</view>
								<view class="font-weight-bold">-￥{{ order.couponPrice }}</view>
							</view>
							<view class="order-detail-pay-cell order-detail-pay-cell--total">
								<view>{{ isDine && order.paid !== 1 ? (checkoutPayable == null ? '预估应付' : '应付金额') : '实付金额' }}</view>
								<view class="font-weight-bold">￥{{ isDine ? dinePayable : order.payPrice }}</view>
							</view>
						</view>
					</list-cell>
					<!-- payment and amount end -->
				</view>
				<view class="order-detail-section">
					<!-- order info begin -->
					<list-cell :hover="false" padding="40rpx 30rpx">
						<view class="w-100 d-flex flex-column">
							<view class="order-detail-card-title">订单信息</view>
							<view class="order-detail-pay-cell">
								<view>下单时间</view>
								<view class="font-weight-bold">{{ formatDateTime(order.createTime )}}</view>
							</view>
							<view class="order-detail-pay-cell">
								<view>下单门店</view>
								<view class="font-weight-bold">{{ order.shop.name }}</view>
							</view>
							<view class="order-detail-pay-cell">
								<view>订单号</view>
								<view class="font-weight-bold order-detail-pay-cell__copy" @click="copyOrderId(order.orderId || order.id)">{{ order.orderId || order.id }} <text class="iconfont-yshop icon-copy"></text></view>
							</view>
						</view>
					</list-cell>
					<!-- order info end -->
				</view>
				<!-- order other info begin -->
				<view class="order-detail-section">
					<list-cell :hover="false" padding="40rpx 30rpx" last>
						<view class="w-100 d-flex flex-column">
							<view class="order-detail-card-title">其他信息</view>
							<view class="order-detail-pay-cell">
								<view>享用方式</view>
								<view class="font-weight-bold">{{ isDine ? '堂食' : (order.orderType == 'takein' ? '自取' : '外卖') }}</view>
							</view>
							<view class="order-detail-pay-cell" v-if="isDine">
								<view>桌号</view>
								<view class="font-weight-bold">{{ order.tableCode || '--' }}</view>
							</view>
							<view class="order-detail-pay-cell" v-if="!isDine">
								<view>取餐时间</view>
								<view class="font-weight-bold">{{order.getTime ? formatDateTime(order.getTime) : '立即取餐'}}</view>
							</view>
							<view class="order-detail-pay-cell" v-if="!isDine">
								<view>制作完成时间</view>
								<view class="font-weight-bold">{{ order.deliveryTime ? formatDateTime(order.deliveryTime) : '无' }}</view>
							</view>
							<view class="order-detail-pay-cell">
								<view>备注</view>
								<view class="font-weight-bold">{{ order.remark ? order.remark : '无' }}</view>
							</view>
						</view>
					</list-cell>
				</view>
				<!-- order other info end -->
			</view>
			<view class="order-detail-footer" v-if="!isDine && order.paid > 0 && order.refundStatus == 0">
				<view class="order-detail-footer__btn order-detail-footer__btn--ghost" v-if="order.status < 2" @click="receive(order)">确认收到餐</view>
				<view class="order-detail-footer__btn order-detail-footer__btn--primary" @click="refund(order)">申请退款</view>
			</view>
		</view>
	</view>
</template>

<script setup>
import {
  ref,
  computed
} from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { formatDateTime } from '@/utils/util'
import { DINE_ONLINE_PAYMENT_ENABLED } from '@/config'
import cookie from '@/utils/cookie'
import {
  orderDetail,
  orderReceive,
  dineOrderGuestDetail,
  dineRequestOfflinePayment,
  dineStartOnlinePayment,
  dineReconcilePayment,
  dineSwitchOfflinePayment,
  dineCheckoutPreview,
} from '@/api/order'
import { isWeixin } from '@/utils/util'
import { useMainStore } from '@/store/store'
import TableItemThumbnail from '@/components/table-item-thumbnail/table-item-thumbnail.vue'
import { createOrderUpdates } from '@/utils/order-updates'
const title = ref('订单详情')
const openLottery = () => uni.navigateTo({ url: '/pages-user/mine/lottery' })
const main = useMainStore()
const guestMode = ref(false)
const guestOrderId = ref('')
const paying = ref(false)
const canWechatPay = ref(DINE_ONLINE_PAYMENT_ENABLED)
const canAlipay = ref(false)
const checkoutPayable = ref(null)
let refreshTimer
let detailFlight, detailDirty = false, detailGeneration = 0
const detailError = ref('')
const backgroundDetail = () => detail(guestOrderId.value).catch(() => { detailError.value = '订单暂未更新，当前为上次数据' })
const updates = createOrderUpdates({ token: () => main.token || cookie.get('accessToken') || '', refresh: backgroundDetail })
const order = ref({
	shop:{name:''},
	statusDto:{payType:''}
})
const numForMading = ref(5)

// 堂食订单：dineType==1 走新状态机展示
const isDine = computed(() => order.value.dineType == 1)
const groupedCheckout = computed(() => order.value.payType === 'table_checkout_offline' || String(order.value.payType || '').startsWith('online_pending_table_'))
const openTableBill = () => uni.navigateTo({ url: '/pages-checkout/table/table' })
const onlinePending = computed(() => String(order.value.payType || '').startsWith('online_pending_'))
const pendingPayType = computed(() => String(order.value.payType || '').replace('online_pending_table_', '').replace('online_pending_', ''))
const canRetryOnline = computed(() => pendingPayType.value === 'weixin' ? canWechatPay.value : canAlipay.value)
const dinePayable = computed(() => {
	const amount = groupedCheckout.value ? order.value.payableAmount : checkoutPayable.value ?? (order.value.paid === 1 || order.value.orderState < 50 ? order.value.payPrice : null)
	return amount == null ? '--' : Number(amount).toFixed(2)
})
const dinePayTypeLabel = computed(() => {
	if (onlinePending.value) return pendingPayType.value === 'weixin' ? '微信支付中' : '支付宝支付中'
	if (order.value.paid === 1) return order.value.payType === 'weixin' ? '微信支付' : order.value.payType === 'alipay' ? '支付宝支付' : '线下支付'
	return order.value.orderState === 50 ? '待选择' : '线下支付'
})
const dineStepThresholds = [20, 30, 40, 50]
const dineStepLabels = ['已下单', '制作中', '已出品', '已上桌']

onLoad((option) => {
	// #ifdef H5
	canWechatPay.value = DINE_ONLINE_PAYMENT_ENABLED && !isWeixin()
	canAlipay.value = DINE_ONLINE_PAYMENT_ENABLED && !isWeixin()
	// #endif
	guestMode.value = option.guest === '1'
	guestOrderId.value = option.id
	void backgroundDetail()
})

onShow(() => {
	if (guestMode.value && isDine.value && order.value.paid === 1) return
	if (onlinePending.value && !groupedCheckout.value) reconcilePayment(false)
	else if (guestOrderId.value) void backgroundDetail()
	if (guestOrderId.value) {
		clearInterval(refreshTimer)
		refreshTimer = setInterval(() => { void backgroundDetail() }, guestMode.value ? 2000 : 5000)
	}
	updates.start()
})

onHide(() => {
	clearInterval(refreshTimer)
	detailGeneration++; detailDirty = false; updates.stop()
})

onUnload(() => {
	clearInterval(refreshTimer)
	detailGeneration++; detailDirty = false; updates.stop()
})

const detail = (id) => {
	detailDirty = true
	if (detailFlight) return detailFlight
	detailFlight = (async () => {
		while (detailDirty) {
			detailDirty = false
			await detailOnce(id)
		}
	})().finally(() => { detailFlight = undefined })
	return detailFlight
}
const detailOnce = async(id) => {
	const current = detailGeneration
	const identity = () => JSON.stringify([main.token, main.tableInfo?.tableId, main.tableInfo?.sessionToken])
	const owner = identity()
	const valid = () => current === detailGeneration && owner === identity()
	let data
	if (guestMode.value) {
		const tableInfo = main.tableInfo || {}
		// 桌台绑定缺失时停止轮询，继续要求重新扫码。
		if (!tableInfo.tableId || !tableInfo.sessionToken) {
			clearInterval(refreshTimer)
			uni.showToast({
				title: '桌台会话已失效，请重新扫描桌码',
				icon: 'none',
				duration: 2000
			})
			setTimeout(() => {
				uni.switchTab({ url: '/pages/menu/menu' })
			}, 1500)
			return
		}
		data = await dineOrderGuestDetail({
			orderId: id,
			tableId: tableInfo.tableId,
			tableSessionToken: tableInfo.sessionToken
		})
	} else {
		data = await orderDetail(id)
	}
	if (data && valid()) {
		if (JSON.stringify(order.value) !== JSON.stringify(data)) order.value = data
		detailError.value = ''
		if (data.dineType == 1 && data.orderState >= 50 && !groupedCheckout.value && main.tableInfo?.sessionToken) {
			try {
				const payable = await dineCheckoutPreview({ orderId: data.orderId,
					tableId: main.tableInfo.tableId, tableSessionToken: main.tableInfo.sessionToken })
				if (valid()) checkoutPayable.value = payable
			} catch (error) { if (valid()) checkoutPayable.value = null }
		} else checkoutPayable.value = null
	}
}
const checkoutData = () => ({
	orderId: order.value.orderId,
	tableId: main.tableInfo?.tableId,
	tableSessionToken: main.tableInfo?.sessionToken
})
const requestOffline = async () => {
	if (paying.value) return
	paying.value = true
	try {
		await dineRequestOfflinePayment(checkoutData())
		uni.showToast({ title: '已呼叫服务员', icon: 'success' })
		await detail(guestOrderId.value)
	} finally { paying.value = false }
}
const startOnline = async payType => {
    if (!DINE_ONLINE_PAYMENT_ENABLED) {
        uni.showToast({ title: '请联系服务员进行商户码线下结账', icon: 'none' })
        return
    }
	if (paying.value) return
	paying.value = true
	try {
		const request = { ...checkoutData(), payType, platform: 'h5' }
		// #ifdef MP-WEIXIN
		request.platform = 'mini'
		request.wxCode = (await uni.login({ provider: 'weixin' })).code
		// #endif
		const result = await dineStartOnlinePayment(request)
		if (result.tradeType === 'JSAPI') {
			// #ifdef MP-WEIXIN
			await new Promise((resolve, reject) => uni.requestPayment({
				provider: 'wxpay',
				timeStamp: result.data.timeStamp,
				nonceStr: result.data.nonceStr,
				package: result.data.package,
				signType: 'MD5',
				paySign: result.data.paySign,
				success: resolve,
				fail: reject
			}))
			uni.showToast({ title: '支付结果确认中', icon: 'none' })
			await detail(guestOrderId.value)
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
	} catch (error) {
		uni.showToast({ title: '支付未完成，请查看订单状态', icon: 'none' })
		await detail(guestOrderId.value)
	} finally { paying.value = false }
}
const reconcilePayment = async switchOffline => {
	if (paying.value) return
	paying.value = true
	try {
		if (switchOffline) {
			const { confirm } = await new Promise(resolve => uni.showModal({
				title: '转为线下支付',
				content: '系统将先查询并关闭线上交易。确认关闭后，再呼叫服务员展示商户收款码。',
				success: resolve,
				fail: () => resolve({ confirm: false })
			}))
			if (!confirm) return
		}
		const result = await (switchOffline ? dineSwitchOfflinePayment : dineReconcilePayment)(checkoutData())
		uni.showToast({ title: result.message, icon: 'none', duration: 3000 })
		if (result.status === 'SETTLED') {
			const payType = pendingPayType.value
			order.value = { ...order.value, paid: 1, orderState: 70, orderStateTitle: '已结账', payType }
			clearInterval(refreshTimer)
			closeOrderSocket()
		} else await detail(guestOrderId.value)
	} finally { paying.value = false }
}
const openLocation = () => {
	let shop = order.value.shop;
	uni.openLocation({
		address: shop.addressMap + shop.address + " " + shop.name,
		latitude: parseFloat(shop.lat),
		longitude: parseFloat(shop.lng),
		fail(res) {
			console.log(res);
		}
	});
}
const makePhoneCall = () =>{
	let shop = order.value.shop;
	uni.makePhoneCall({
		phoneNumber: shop.mobile,
		fail(res) {
			console.log(res)
		}
	})
}
// 复制订单号
const copyOrderId = (id) => {
	uni.setClipboardData({
		data: String(id),
		success() {
			uni.showToast({ title: '订单号已复制', icon: 'none' })
		}
	})
}

// 确认收到货
const receive  = async(order) => {
	let data = await orderReceive({uni:order.orderId});
	if (data) {
		await getOrders(true)
	}
}
//提交退款
const refund = (order) => {
	uni.navigateTo({
		url: '/pages-order/orders/refund?orderId=' + order.orderId + '&payPrice=' + order.payPrice + '&totalPrice=' + order.totalPrice
	})
}

</script>

<style lang="scss" scoped>
$order-detail-body-padding-bottom: 160rpx;
$order-detail-thumb-size: 120rpx;
$order-detail-thumb-radius: 12rpx;
$order-detail-pay-cell-gap: 32rpx;
$order-detail-steps-icon-size: 60rpx;
$order-detail-steps-margin-y: 30rpx;
$order-detail-steps-label-gap: $spacing-col-sm;
$order-detail-shop-icon-size: 45rpx;
$order-detail-shop-icon-gap: 40rpx;

/* #ifdef H5 */
page {
	min-height: 100%;
	background-color: $bg-page;
}
/* #endif */

.order-detail-page {
	min-height: 100vh;
	padding: $spacing-row-base;
	color: $text-color-base;
	background: $bg-page;

	// 与全局暗色工具类保持一致
	.text-color-base {
		color: $text-color-base !important;
	}

	.text-color-assist {
		color: $text-color-assist !important;
	}

	.text-color-primary {
		color: $color-primary !important;
	}

	.iconfont-yshop {
		color: $text-color-base;
	}

	&__body {
		padding-bottom: $order-detail-body-padding-bottom;
	}

	&__thumb {
		flex-shrink: 0;
		width: $order-detail-thumb-size;
		height: $order-detail-thumb-size;
		margin-right: $spacing-row-lg;
		border-radius: $order-detail-thumb-radius;
	}

	&__shop-icon {
		font-size: $order-detail-shop-icon-size;
		color: $text-color-base;

		&--last {
			margin-right: 0;
		}

		&:not(&--last) {
			margin-right: $order-detail-shop-icon-gap;
		}
	}
}

// 区块卡片
.order-detail-section {
	margin-bottom: $spacing-row-lg;
	background: $bg-color;
	border: 1rpx solid $border-color;
	border-radius: $border-radius-base;
	box-shadow: $box-shadow-card;
	overflow: hidden;
}

// 卡片标题
.order-detail-card-title {
	position: relative;
	margin-bottom: 30rpx;
	padding-left: 20rpx;
	font-size: $font-size-base;
	font-weight: bold;
	color: $text-color-base;

	&::before {
		content: '';
		position: absolute;
		left: 0;
		top: 50%;
		transform: translateY(-50%);
		width: 6rpx;
		height: 26rpx;
		border-radius: 3rpx;
		background: $color-primary;
	}
}

// 取餐号 / 状态 Hero
.order-detail-hero {
	display: flex;
	flex-direction: column;
	align-items: center;

	&__label {
		margin-bottom: 6rpx;
		font-size: $font-size-sm;
		color: $text-color-assist;
		letter-spacing: 6rpx;
	}

	&__num {
		font-size: 96rpx;
		font-weight: bold;
		line-height: 1.3;
		color: $text-color-base;
	}

	&__state {
		font-size: 56rpx;
		font-weight: bold;
		line-height: 1.4;
		color: $text-color-base;
	}
}

// 排队提示
.order-detail-waiting-tip {
	display: flex;
	align-items: center;
	justify-content: center;
	margin: 20rpx 0 30rpx;
	padding: 16rpx 30rpx;
	font-size: $font-size-base;
	color: $text-color-assist;
	background: $bg-color-grey;
	border: 1rpx solid $border-color;
	border-radius: 32rpx;

	&__num {
		margin: 0 10rpx;
		font-size: $font-size-lg;
		font-weight: bold;
		color: $text-color-base;
	}
}

.dine-payment-actions { display: flex; flex-direction: column; gap: 16rpx; margin-top: 20rpx; }
.dine-payment-actions button { width: 100%; }
.order-detail-settlement-tip {
	margin: 20rpx 0 30rpx;
	padding: 24rpx 30rpx;
	font-size: $font-size-base;
	line-height: 1.7;
	color: $text-color-assist;
	background: rgba($color-primary, 0.12);
	border: 1rpx solid $color-primary;
	border-radius: $border-radius-base;

	&__title {
		margin-bottom: 8rpx;
		font-size: $font-size-lg;
		font-weight: bold;
		color: $text-color-base;
	}
}

// 商品行
.order-detail-goods-row {
	display: flex;
	align-items: center;
	width: 100%;
	margin-bottom: 30rpx;

	&:last-child {
		margin-bottom: 0;
	}

	&__right {
		flex-shrink: 0;
	}
}

// 信息行
.order-detail-pay-cell {
	display: flex;
	align-items: center;
	justify-content: space-between;
	width: 100%;
	margin-bottom: $order-detail-pay-cell-gap;
	font-size: $font-size-base;
	color: $text-color-base;

	& > view:first-child {
		flex-shrink: 0;
		margin-right: 30rpx;
		color: $text-color-assist;
	}

	& > view:last-child {
		text-align: right;
		word-break: break-all;
	}

	&:last-child {
		margin-bottom: 0;
	}

	&--total {
		margin-top: 8rpx;
		margin-bottom: 0;
		padding-top: 30rpx;
		border-top: 1rpx dashed $border-color;
		font-size: $font-size-lg;

		& > view:first-child {
			color: $text-color-base;
		}

		& > view:last-child {
			color: $text-color-base;
			font-weight: bold;
		}
	}

	&__copy {
		.iconfont-yshop {
			margin-left: 8rpx;
			font-size: $font-size-sm;
			color: $text-color-assist;
		}
	}
}

// 步骤条
.order-detail-steps {
	&__icons {
		display: flex;
		margin: $order-detail-steps-margin-y 0;
	}

	&__icon-item {
		flex: 1;
		display: flex;
		align-items: center;
		justify-content: center;

		image {
			width: 80rpx;
			height: 80rpx;
		}
	}

	&__icon--inactive {
		color: $text-color-light-muted;
	}

	&__labels {
		display: flex;
		margin-bottom: 30rpx;
	}

	&__label {
		flex: 1;
		display: flex;
		align-items: center;
		justify-content: center;
		font-size: $font-size-base;
		color: $text-color-light-muted;

		&--active {
			font-weight: bold;
			color: $text-color-base;

			.order-detail-steps__line {
				background-color: $color-primary;
			}
		}
	}

	&__line {
		flex: 1;
		height: 2rpx;
		background-color: $border-color;
		transform: scaleY(0.5);

		&--transparent {
			background-color: transparent;
		}
	}

	&__text {
		margin: 0 $order-detail-steps-label-gap;
	}

	.icon-lamp,
	.icon-daojishi,
	.icon-takeout,
	.icon-doorbell {
		font-size: $order-detail-steps-icon-size;
	}
}

// 底部操作栏
.order-detail-footer {
	position: fixed;
	right: 0;
	bottom: 0;
	left: 0;
	z-index: 100;
	display: flex;
	align-items: center;
	justify-content: flex-end;
	padding: 20rpx 30rpx;
	padding-bottom: calc(20rpx + constant(safe-area-inset-bottom));
	padding-bottom: calc(20rpx + env(safe-area-inset-bottom));
	background: rgba($bg-page, 0.96);
	border-top: 1rpx solid $border-color;

	&__btn {
		min-width: 220rpx;
		padding: 16rpx 44rpx;
		font-size: $font-size-base;
		text-align: center;
		border-radius: 40rpx;

		&+& {
			margin-left: 24rpx;
		}

		&--ghost {
			color: $text-color-base;
			border: 1rpx solid $border-color-strong;
		}

		&--primary {
			font-weight: bold;
			color: $color-on-primary;
			background: $color-primary;
		}
	}
}
.order-detail-hero__state { font-family: $font-heading; color: #E6CD94; font-size: 48rpx; letter-spacing: 4rpx; }
.order-detail-page .order-detail-section { border-radius: 14rpx; border-color: $border-color; }
.order-detail-pay-cell { gap: 24rpx; line-height: 1.7; }
.order-detail-pay-cell > view:last-child { min-width: 0; overflow-wrap: anywhere; text-align: right; }
.order-detail-goods-row .font-size-lg { font-family: $font-heading; }
.dine-payment-actions button { min-height: 48px; border: 1rpx solid $border-color-strong; border-radius: 10rpx; background: $bg-color-grey; color: $text-color-base; }
.dine-payment-actions button:first-child { background: $color-burgundy; border-color: #8B3537; }
</style>
