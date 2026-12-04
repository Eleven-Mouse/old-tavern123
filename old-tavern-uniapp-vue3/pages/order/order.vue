<template>
	<uv-navbar
	  :fixed="false"
	  :title="title"
	  left-arrow
	  @leftClick="$onClickLeft"
	/>
	<view class="container order-page">
		<view class="order-intro"><text class="tavern-kicker">YOUR EVENING</text><text class="order-intro__title tavern-heading">这一夜的酒单</text><text class="order-intro__caption">本次消费与付款进度</text></view>
		<view class="bg-white">
			<uv-tabs :list="tabList" :current="current" @change="change" keyName="name" :scrollable="false"></uv-tabs>
		</view>
		<view v-if="isTableTab" class="order-page__list">
			<view v-if="bill && bill.orders.length" class="bill-card" @tap="checkoutTable">
				<view class="receipt-head"><text class="receipt-table">{{ bill.tableCode }} · 本桌账单</text><text class="receipt-tag">{{ tableProgress }}</text></view>
				<view class="bill-preview"><table-item-thumbnail v-for="(line, index) in previewItems" :key="index" :item-id="line.id" :image="line.image" class="receipt-thumb" /><view class="bill-preview-info"><text class="bill-preview-name">{{ previewText }}</text><text class="receipt-caption">共 {{ bill.quantity }} 份 · {{ (bill.batches?.length || bill.orders.length) }} 次点单</text></view></view>
				<view class="receipt-row bill-card-bottom"><view><text class="receipt-caption">{{ hasUnpaid ? '待付 ' : '已付 ' }}</text><text class="bill-card-amount">¥{{ billMoney(hasUnpaid ? bill.unpaidAmount : bill.paidAmount) }}</text></view><text class="bill-card-link">查看账单详情 ›</text></view>
			</view>
			<view v-if="billError" class="order-item" @tap="getOrders(true)">{{ billError }}，点击重试</view>
			<uv-empty v-if="bill && !bill.orders.length" mode="order" text="本次开台暂无订单"></uv-empty>
			<view v-if="bill && bill.orders.length" class="receipt-footer-space"></view>
			<view v-if="bill && bill.orders.length" class="receipt-footer"><view class="receipt-footer-total"><text class="receipt-caption">本桌待付</text><text>¥{{ billMoney(bill.unpaidAmount) }}</text></view><button class="receipt-add" @tap="continueOrdering">继续加单</button><button v-if="hasUnpaid" class="receipt-checkout" @tap="checkoutTable">去结账</button></view>
		</view>
		<view v-else-if="!isReservationTab" class="order-page__list d-flex flex-column w-100">
			<view class="order-item" v-for="item in orders" :key="item.orderId" @tap="detail(item.orderId)">
				<view class="order-item__header d-flex align-items-center justify-content-between">
					<view class="d-flex align-items-center flex-fill overflow-hidden">
						<view class="font-size-lg text-color-base text-truncate">{{ item.shopName }}</view>
						<view class="font-size-sm text-color-assist order-item__table" v-if="item.tableCode">桌号 {{ item.tableCode }}</view>
					</view>
					<view class="font-size-medium order-item__state" :class="item.orderState >= 0 && item.orderState < 70 ? 'order-item__state--active' : 'order-item__state--done'">
						{{ item.orderStateTitle }}
					</view>
				</view>
				<view class="order-item__goods d-flex align-items-center">
					<table-item-thumbnail v-if="firstGoods(item).id" :item-id="firstGoods(item).id" :image="firstGoods(item).image || ''" member class="order-item__thumb" />
					<view class="flex-fill d-flex flex-column overflow-hidden ml-2">
						<view class="font-size-medium text-color-base text-truncate">{{ firstGoods(item).title }}</view>
						<view class="font-size-sm text-color-assist mt-1" v-if="firstGoods(item).spec">{{ firstGoods(item).spec }}</view>
					</view>
					<view class="font-size-sm text-color-assist order-item__count">共{{ item.totalNum }}件</view>
				</view>
				<view class="order-item__meta d-flex align-items-center justify-content-between">
					<view class="font-size-sm text-color-assist">{{ formatDateTime(item.createTime) }}</view>
					<view class="d-flex font-size-sm text-color-base align-items-center">
						<view class="order-item__summary">本桌已付</view>
						<view class="font-size-lg">￥{{ item.payPrice }}</view>
					</view>
				</view>
			</view>
		</view>
		<view v-else class="order-page__list d-flex flex-column w-100">
			<view v-for="item in reservations" :key="item.id" class="order-item reservation-item">
				<view class="order-item__header d-flex align-items-center justify-content-between">
					<view class="d-flex align-items-center"><view class="reservation-tag">预约</view><view class="font-size-lg text-color-base">预约订座</view></view>
					<view class="font-size-medium order-item__state" :class="item.status < 2 ? 'order-item__state--active' : 'order-item__state--done'">{{ reservationStatus(item.status) }}</view>
				</view>
				<view class="reservation-item__content"><text>到店时间：{{ formatDateTime(item.arriveTime) }}</text><text>{{ reservationProducts(item) }}</text><text v-if="item.partySize">预约人数：{{ item.partySize }} 人</text></view>
			</view>
		</view>
		<uv-empty v-if="!isTableTab && (isReservationTab ? reservations : orders).length == 0" mode="order"></uv-empty>
	</view>
</template>


<script setup>
import {
  ref,
  computed,
  watch
} from 'vue'
import { useMainStore } from '@/store/store'
import { storeToRefs } from 'pinia'
import { onShow,onHide,onUnload,onPullDownRefresh,onReachBottom} from '@dcloudio/uni-app'
import { formatDateTime } from '@/utils/util'
import {
  dineOrderList,
  dineTableBillV2 as dineTableBill
} from '@/api/order'
import { reservationPage } from '@/api/reservation'
import TableItemThumbnail from '@/components/table-item-thumbnail/table-item-thumbnail.vue'
import { createOrderUpdates } from '@/utils/order-updates'
const main = useMainStore()
const { isLogin, tableInfo, member, token } = storeToRefs(main)
const title = ref('我的订单')

const page = ref(1)
const pageSize = ref(10)
const orders = ref([])
const reservations = ref([])
const hasMore = ref(true)
const tabList = computed(() => isLogin.value ? [{
			scope: 0,
			name: '本桌账单',
		}, {
			scope: 1,
			name: '历史订单'
		}, {
			scope: 2,
			name: '预约订单'
		}] : [{
			scope: 0,
			name: '本桌账单'
		}])
const current = ref(0)
const scope = ref(0)
const isReservationTab = computed(() => isLogin.value && scope.value === 2)
const isTableTab = computed(() => scope.value === 0 && !!tableInfo.value?.tableId && !!tableInfo.value?.sessionToken)
const bill = ref(null)
const billError = ref('')
const previewItems = computed(() => (bill.value?.orders || []).flatMap(order => order.items || []).filter(item => item.image).slice(0, 2))
const previewText = computed(() => {
	const names = [...new Set((bill.value?.orders || []).flatMap(order => (order.items || []).map(item => item.title)))]
	return names.slice(0, 2).join('、') + (names.length > 2 ? ' 等' : '')
})
const tableProgress = computed(() => {
	const unpaid = (bill.value?.orders || []).filter(order => !order.paid)
	if (!unpaid.length) return '已结清'
	if (unpaid.some(order => order.onlinePending)) return '付款确认中'
	if (unpaid.some(order => order.state < 50)) return '出品中'
	return '待结账'
})
const hasUnpaid = computed(() => (bill.value?.orders || []).some(order => !order.paid))
const continueOrdering = () => uni.switchTab({ url: '/pages/menu/menu' })
const checkoutTable = () => uni.navigateTo({
	url: '/pages-checkout/table/table',
	fail: error => {
		console.warn('本桌账单详情跳转失败', error.errMsg)
		uni.showToast({ title: '账单详情暂时无法打开，请重试', icon: 'none' })
	}
})
const billMoney = value => Number(value || 0).toFixed(2)
let visible = false
let timer
let generation = 0
let loading = false
let refreshPending = false
const identityKey = () => JSON.stringify([isLogin.value, member?.value?.id, token?.value, tableInfo.value?.tableId, tableInfo.value?.sessionToken])
const contextKey = () => JSON.stringify([scope.value, identityKey()])
const stopPolling = () => { clearTimeout(timer); generation += 1; loading = false; refreshPending = false; updates.stop(); uni.hideLoading(); uni.stopPullDownRefresh() }
const schedule = () => { clearTimeout(timer); if (visible && isTableTab.value) timer = setTimeout(() => getOrders(true, true), 2000) }
const updates = createOrderUpdates({ token: () => token.value || '', refresh: () => {
  if (visible && isTableTab.value) return getOrders(true, true)
} })

// 卡片简介只展示第一件商品
const firstGoods = computed(() => {
	return (order) => {
		let list = order.cartInfo || []
		return list.length > 0 ? list[0] : {}
	}
})

onShow(() => {
	visible = true
	if (isTableTab.value) updates.start()
	getOrders(true, true)
})
onHide(() => { visible = false; stopPolling() })
onUnload(() => { visible = false; stopPolling() })
watch(identityKey, () => {
	stopPolling()
	bill.value = null
	billError.value = ''
	orders.value = []
	reservations.value = []
	if (visible) { if (isTableTab.value) updates.start(); getOrders(true, true) }
})
watch(scope, () => {
	stopPolling()
	if (visible) { if (isTableTab.value) updates.start(); getOrders(true, true) }
})
onPullDownRefresh(() => {
	 getOrders(true)
})
onReachBottom(() => {
	if (!isTableTab.value && hasMore.value) {
		getOrders(false)
	}
})

// tab栏切换
const change = (e) => {
	current.value = tabList.value.findIndex(tab => tab.scope === e.scope)
	scope.value = e.scope
}

const reservationStatus = (status) => ({ 0: '待确认', 1: '已确认', 2: '已到店', 3: '已取消' }[status] || '未知状态')
const reservationProducts = (reservation) => {
	try {
		const items = JSON.parse(reservation.productItems || '[]')
		return items.length ? items.map(item => `${item.name} x${item.count}`).join('、') : '仅预约桌台'
	} catch (error) {
		return '预约酒品信息待确认'
	}
}

const getOrders = async(isRefresh = false, silent = false) => {
	if (loading) { if (isTableTab.value && isRefresh) refreshPending = true; uni.stopPullDownRefresh(); return }
	loading = true
	const request = ++generation
	const context = contextKey()
	const tableMode = isTableTab.value
	const reservationMode = isReservationTab.value
	if (!silent) uni.showLoading({ title: '加载中' })
	if(isRefresh) {
		page.value = 1
		hasMore.value = true
	}
	try {
	if (tableMode) {
		const data = await dineTableBill({ tableId: tableInfo.value.tableId, tableSessionToken: tableInfo.value.sessionToken })
		if (request !== generation || context !== contextKey()) return
		if (JSON.stringify(bill.value) !== JSON.stringify(data)) bill.value = data
		billError.value = ''
		hasMore.value = false
		return
	}
	let ordersData = []
	if (reservationMode) {
		const data = await reservationPage({ pageNo: page.value, pageSize: pageSize.value })
		ordersData = data?.list || []
	} else if (isLogin.value) {
		ordersData = await dineOrderList({page:page.value, limit:pageSize.value, scope:scope.value})
	}
	if (request !== generation || context !== contextKey()) return
	if(ordersData) {
		if (reservationMode) reservations.value = isRefresh ? ordersData : reservations.value.concat(ordersData)
		else orders.value = isRefresh ? ordersData : orders.value.concat(ordersData)
		hasMore.value = ordersData.length >= pageSize.value
		page.value += 1
	}
	} catch (error) {
		if (request === generation && context === contextKey()) {
			if (tableMode) { billError.value = bill.value ? '刷新失败，账单可能不是最新' : '账单暂不可用，请确认桌码仍有效' }
			else uni.showToast({ title: '订单加载失败，请下拉重试', icon: 'none' })
		}
	} finally {
		if (request === generation) {
			loading = false
			uni.stopPullDownRefresh()
			uni.hideLoading()
			if (refreshPending && visible && isTableTab.value) {
				refreshPending = false
				void getOrders(true, true)
			} else schedule()
		}
	}
}
const detail = (id) => {
	uni.navigateTo({
		url: '/pages-order/orders/detail?id=' + encodeURIComponent(id) + '&guest=' + (isTableTab.value || !isLogin.value ? '1' : '0')
	})
}

</script>

<style lang="scss" scoped>
.bill-card { padding: 30rpx; border: 1rpx solid $border-color; border-top: 3rpx solid $color-primary; border-radius: 6rpx; background: linear-gradient(145deg, #241011, $bg-color); }
.receipt-head, .receipt-row { display: flex; align-items: center; justify-content: space-between; gap: 16rpx; }
.receipt-table { font-size: 30rpx; font-family: $font-heading; }
.receipt-tag { flex-shrink: 0; color: #EEB5BB; background: $color-primary-bg; padding: 6rpx 14rpx; border-radius: 20rpx; font-size: 22rpx; }
.receipt-caption { font-size: 23rpx; color: $text-color-assist; line-height: 1.7; }
.bill-preview { display: flex; align-items: center; gap: 12rpx; margin: 30rpx 0; }
.receipt-thumb { width: 80rpx; height: 80rpx; border-radius: 10rpx; flex-shrink: 0; background: $bg-color-grey; }
.bill-preview-info { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 8rpx; font-size: 26rpx; }
.bill-preview-name { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; line-height: 1.6; }
.bill-card-bottom { padding-top: 24rpx; border-top: 1rpx solid $border-color; }
.bill-card-amount { font-size: 38rpx; font-weight: 600; }
.bill-card-link { font-size: 23rpx; color: #EEB5BB; }
.receipt-footer-space { height: 160rpx; }
.receipt-footer { position: fixed; left: 0; right: 0; bottom: 0; bottom: var(--window-bottom, 0px); padding: 20rpx 28rpx; padding-bottom: calc(20rpx + env(safe-area-inset-bottom)); background: $bg-color; border-top: 1rpx solid $border-color; display: flex; align-items: center; gap: 14rpx; z-index: 20; }
.receipt-footer-total { display: flex; flex-direction: column; margin-right: auto; font-size: 34rpx; }
.receipt-footer button { margin: 0; padding: 0 24rpx; font-size: 26rpx; line-height: 76rpx; border-radius: 12rpx; }
.receipt-add { background: $bg-color-grey; color: $text-color-base; }
.receipt-checkout { background: $color-primary-gradient; color: $color-on-primary; font-weight: 600; }
// 订单页局部 token（与 uni.scss 全局变量配合）
$order-list-padding-x: $spacing-row-base;
$order-list-padding-bottom: 0;
$order-item-gap: $spacing-row-lg;
$order-section-gap: $spacing-row-base;
$order-thumb-size: 120rpx;
$order-thumb-radius: 8rpx;

.order-page {
	--order-thumb-size: #{$order-thumb-size};

	&__list {
		padding: $order-list-padding-x;
		padding-bottom: $order-list-padding-bottom;
	}
}

.order-item {
	margin-bottom: $order-item-gap;
}

/* 与点单页保持一致的深色酒吧主题 */
page {
	background: $bg-page;
}

:deep(.uv-navbar),
:deep(.uv-tabs),
:deep(.uv-tabs__wrapper) {
	background: $bg-page !important;
}

:deep(.uv-navbar__content__title),
:deep(.uv-navbar__content__left__text) {
	color: $text-color-base !important;
	font-size: 28rpx !important;
	font-weight: 600;
}

:deep(.uv-tabs__wrapper__nav__item__text) {
	font-size: 23rpx !important;
	color: $text-color-assist !important;
}

:deep(.uv-tabs__wrapper__nav__line) {
	background: $color-primary !important;
}

.order-page {
	min-height: 100vh;
	padding: 0 20rpx 28rpx;
	background: $bg-page;
}

.order-page > .bg-white {
	margin: 0 -20rpx 20rpx;
	background: $bg-page !important;
	border-bottom: 1rpx solid $border-color;
}

.order-item {
	padding: 24rpx;
	margin-bottom: 18rpx;
	border: 1rpx solid $border-color;
	border-radius: $border-radius-sm;
	background: $bg-color;

	.text-color-base {
		color: $text-color-base !important;
	}

	.text-color-assist {
		color: $text-color-assist !important;
	}

	.font-size-lg:not(.text-color-assist) {
		color: $text-color-base;
	}
}

.order-item__header {
	margin-bottom: $order-section-gap;
}

.order-item__table {
	margin-left: 16rpx;
	padding: 2rpx 12rpx;
	border: 1rpx solid $border-color;
	border-radius: 18rpx;
}

.order-item__state {
	flex-shrink: 0;
	margin-left: 16rpx;
	padding: 4rpx 16rpx;
	border-radius: 18rpx;
	font-size: 22rpx;
	color: $text-color-assist;
	background: $bg-color-grey;

	&--active {
		color: $color-on-primary;
		background: $color-primary;
	}
}

.order-item__thumb {
	flex-shrink: 0;
	width: var(--order-thumb-size);
	height: var(--order-thumb-size);
	border-radius: $order-thumb-radius;
}

.order-item__count {
	flex-shrink: 0;
	margin-left: 16rpx;
}

.order-item__meta {
	padding-top: 16rpx;
	border-top: 1rpx solid $border-color;
}

.order-item__summary {
	margin-right: $order-section-gap;
}

.reservation-tag {
	margin-right: 12rpx;
	padding: 4rpx 12rpx;
	border-radius: 16rpx;
	color: $color-on-primary;
	background: $color-primary;
	font-size: 22rpx;
}

.reservation-item__content {
	display: flex;
	flex-direction: column;
	gap: 12rpx;
	color: $text-color-assist;
	font-size: 26rpx;
}
.order-intro { display: flex; flex-direction: column; gap: 14rpx; padding: 28rpx 4rpx 36rpx; }
.order-intro__title { font-size: 42rpx; }
.order-intro__caption { color: $text-color-assist; font-size: 24rpx; }
.container.order-page .order-item { border-radius: 6rpx; padding: 28rpx; border-color: $border-color; }
.container.order-page .order-item__header { font-family: $font-heading; line-height: 1.7; }
.container.order-page .order-item__meta { margin-top: 16rpx; line-height: 1.7; }

.order-intro { border-bottom: 1rpx solid $border-color-light; margin-bottom: 20rpx; }
.order-intro__title { font-size: 40rpx; }
.receipt-head { align-items: flex-start; flex-wrap: wrap; }
.receipt-table { line-height: 1.6; }
.receipt-tag { font-size: 24rpx; border-radius: 4rpx; }
.receipt-caption, .bill-card-link { font-size: 24rpx; }
.receipt-row { flex-wrap: wrap; }
.receipt-footer button { min-height: 44px; border-radius: 6rpx; }
.order-item__header { flex-wrap: wrap; gap: 16rpx; }
.order-item__state { margin-left: 0; border-radius: 4rpx; }
.order-item__meta { flex-wrap: wrap; gap: 16rpx; }
</style>
