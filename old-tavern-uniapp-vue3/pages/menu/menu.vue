<template>
	<layout>
		<uv-navbar
		  :fixed="false"
		  :title="pageTitle"
		  left-arrow
		  @leftClick="$onClickLeft"
		/>
		
		<view class="container" v-if="!loading && !needScan">
		<view class="main">
			<image class="menu-background" src="/static/tavern/menu-background.jpg" mode="aspectFill" />
			<view class="nav">
				<view class="header">
					<view class="menu-brand">
						<text class="menu-heading tavern-heading">今夜酒单</text>
					</view>
					<image class="menu-logo" src="/static/tavern/menu-wordmark.png" mode="aspectFit" aria-label="旧约" />
					<view class="right" v-if="orderType == 'desk' && tableInfo.tableId">
						<view class="table-exit-btn" @tap="exitTable">退出桌台</view>
					</view>
				</view>
				<view class="menu-table"><text class="menu-table__badge">{{ tableInfo.tableCode }} 桌</text><text>{{ tableInfo.areaName || '堂食点单' }} · 选好后统一提交</text></view>
				<view v-if="pendingOrder" class="pending-order" @tap="retryCurrentPending">有待确认订单，点击重试原订单</view>
				<view class="menu-search"><text class="menu-search__symbol">⌕</text><input v-model.trim="searchKeyword" placeholder="搜索酒名、配料" confirm-type="search" @input="resetMenuScroll" /><button v-if="searchKeyword" @tap="clearSearch">清除</button></view>
			</view>
			<view class="content">
					<scroll-view class="menus" :scroll-into-view="menuScrollIntoView" scroll-with-animation scroll-y :show-scrollbar="false">
						<view class="wrapper">
							<view class="menu" :id="`menu-${item.id}`" :class="{'current': item.id === currentCateId}"
								v-for="item in menuCategories" :key="item.id" @tap="handleMenuTap(item.id)">
								<text>{{ item.name }}</text>
								<view class="dot" v-show="menuCartNum(item.id)">{{ menuCartNum(item.id) }}</view>
							</view>
							<view class="menu" @tap="openMyOrders"><text>我的订单</text></view>
						</view>
					</scroll-view>
					<!-- goods list begin -->
					<scroll-view class="goods" scroll-with-animation scroll-y :scroll-top="cateScrollTop"
						@scroll="handleGoodsScroll">
						<view class="wrapper">
							<view class="list">
								<!-- category begin -->
								<view class="category" v-for="item in visibleGoods" :key="item.id"
									:id="`cate-${item.id}`">
									<view class="title" :class="{ 'subcategory-title': item.isChild }">
										<text>{{ item.name }}</text>
										<image v-if="item.picUrl && categoryThumbnailUrl(item.id, item.picUrl) && !failedCategories[item.id + ':' + item.picUrl]" mode="aspectFill" :src="categoryThumbnailUrl(item.id, item.picUrl)" class="icon" lazy-load @error="categoryThumbnailFailed(item)"></image>
										<view v-else-if="item.picUrl" class="icon category-image-placeholder"></view>
									</view>
									<view class="items">
										<!-- 商品 begin -->
										<view class="good" v-for="good in item.goodsList" :key="good.id">
											<image v-if="!failedThumbnails[good.id + ':' + good.image] && hasProductThumbnail(good.id, good.image)" mode="aspectFill" :src="productThumbnailUrl(good.id, good.image)" class="image" lazy-load
														@error="thumbnailFailed(good)"
														@tap="showGoodDetailModal(item, good)"></image>
											<view v-else class="image image-placeholder" @tap="showGoodDetailModal(item, good)">图片暂不可用</view>
											<view class="right">
												<text class="name">{{ good.storeName }}</text>
												<text v-if="good.storeInfo" class="tips">风味介绍：{{ good.storeInfo }}</text>
												<view class="price_and_action">
													<text class="price">￥{{ good.price }}</text>
													<view class="btn-group">
														<button type="primary" class="btn property_btn"
															hover-class="none" size="mini" aria-label="选择规格"
															@tap="showGoodDetailModal(item, good)">
															+
														</button>
														<view class="dot" v-show="goodCartNum(good.id)">
															{{ goodCartNum(good.id) }}</view>
													</view>
											

												</view>

											</view>
										</view>
										<!-- 商品 end -->
									</view>
								</view>
								<!-- category end -->
								<view v-if="searchKeyword && !visibleGoods.length" class="menu-empty"><view>没有找到这杯酒</view><view>试试其他酒名或配料</view></view>
								<view class="bottom-spacer"></view>
							</view>
						</view>
					</scroll-view>
					<!-- goods list end -->
				</view>
				<!-- content end -->
				<!-- 购物车栏 begin -->
				<view class="cart-box" v-if="cart.length > 0 && isCartShow">
					<view class="mark">
						<image src="/static/tavern/goblet.png" class="cart-img" @tap="openCartPopup"></image>
						<view class="tag">{{ getCartGoodsNumber }}</view>
					</view>
					<view class="price" @tap="openCartPopup"><text class="cart-caption">已选 {{ getCartGoodsNumber }} 份 · 查看清单</text><text>￥{{ getCartGoodsPrice }}</text></view>
					<button type="primary" class="pay-btn" @tap="toPay" :disabled="disabledPay">
						{{ disabledPay ? `差${spread}元起送` : '确认订单 →' }}
					</button>
				</view>
				<!-- 购物车栏 end -->
				<view class="closed-tag" v-if="store.status == 0">门店休息中</view>
			</view>
			<!-- 商品详情模态框 begin -->
			<modal :show="goodDetailModalVisible" class="good-detail-modal" color="#B8AEA1" width="90%" custom
				padding="0rpx" radius="12rpx">
				<view class="product-detail-panel">
				<view class="cover">
					<view class="btn-group">
						<image src="/static/images/menu/close.png" @tap="closeGoodDetailModal"></image>
					</view>
				</view>
				<scroll-view class="detail" scroll-y>
					<view v-if="goodImageList.length" class="image">
						<swiper class="image-swiper" circular indicator-dots :current="detailImageIndex" @change="detailImageIndex = $event.detail.current"
							indicator-color="rgba(255, 255, 255, 0.4)" indicator-active-color="#ffffff">
							<swiper-item v-for="(img, index) in goodImageList" :key="index">
								<image v-if="index === detailImageIndex && detailPreviewUrl(img) && !detailPreviewFailed[index]" :src="detailPreviewUrl(img)" mode="aspectFill" @error="detailPreviewFailed[index] = true"></image>
								<image v-if="index === detailImageIndex && !detailImageFailed[index]" :key="img + ':' + detailRetry" :src="resolveImageUrl(img)" mode="aspectFill" :class="['detail-original', { 'detail-original--loaded': detailImageLoaded[index] }]" @load="detailImageLoaded[index] = true" @error="detailImageFailed[index] = true" @tap="previewOriginal(img)"></image>
								<view v-if="index === detailImageIndex && detailImageFailed[index]" class="detail-image-error" @tap="retryDetailImage(index)">原图加载失败，点击重试</view>
							</swiper-item>
						</swiper>
					</view>

					<view class="wrapper">
						<view class="basic">
							<view class="name">{{ good.storeName }}</view>
							<view class="tips flavor-intro" v-if="good.storeInfo">风味介绍：{{ good.storeInfo }}</view>
							<view class="tips" v-if="good.alcoholDegree">酒感：{{ good.alcoholDegree }}</view>
						</view>
						<view class="properties">
							<view class="property" v-for="(item, index) in good.productAttr" :key="index">
								<view class="title">
									<text class="name">{{ item.attrName }}</text>
								</view>
								<view class="values">
									<view class="value" v-for="(value, key) in item.attrValueArr" :key="key"
										:class="{'default': value == newValue[index]}"
										@tap="changePropertyDefault(index, key,false)">
										{{ value }}
									</view>
								</view>
							</view>
						</view>
						<view class="product-remark">
							<view class="title">
								<text class="name">备注</text>
							</view>
							<input class="remark-input" v-model="good.itemRemark" placeholder="备注（选填，如少冰、过敏或其他要求）"
								placeholder-class="remark-placeholder" maxlength="200" />
						</view>
					</view>
				</scroll-view>
				<view class="action">
					<view class="left">
						<view class="price">￥{{ good.price }}</view>
						<view class="props">
							{{ good.valueStr }}
						</view>
					</view>
					<view class="btn-group">
						<button type="default" plain class="btn" size="mini" hover-class="none"
							@tap="handlePropertyReduce">
							<view class="iconfont iconsami-select"></view>
						</button>
						<view class="number">{{ good.number }}</view>
						<button type="primary" class="btn" size="min" hover-class="none" @tap="handlePropertyAdd">
							<view class="iconfont iconadd-select"></view>
						</button>
					</view>
				</view>
				<view class="add-to-cart-btn" @tap="handleAddToCartInModal">
					<view>加入购物车</view>
				</view>
				</view>
			</modal>
			<!-- 商品详情模态框 end -->
			<!-- 购物车详情popup -->
			<uv-popup ref="popup" mode="bottom" class="cart-popup" bg-color="#121010" round="24rpx"
				:custom-style="{ borderRadius: '24rpx', overflow: 'hidden' }">
				<template #default>
				<view  class="cart-popup">
					 <view class="top">
					  <text @tap="handleCartClear">清空</text>
					 </view>
					 <scroll-view class="cart-list" scroll-y>
					  <view class="wrapper">
					   <view class="item" v-for="(item, index) in cart" :key="item.cartItemId || cartItemKey(item)">
						<view class="left">
						 <view class="name">{{ item.name }}</view>
						 <view class="props">{{ item.valueStr }}</view>
						 <view class="props" v-if="item.itemRemark">{{ item.itemRemark }}</view>
						</view>
						<view class="center">
						 <text>￥{{ (item.price * item.number).toFixed(2) }}</text>
						</view>
						<view class="right">
						 <button type="default" plain size="mini" class="btn" hover-class="none"
							  aria-label="减少数量"
						  @tap="handleCartItemReduce(index)">
							  <view class="quantity-symbol" aria-hidden="true"><view class="quantity-symbol__line" /></view>
						 </button>
						 <view class="number">{{ item.number }}</view>
							 <button type="primary" class="btn" size="mini" hover-class="none"
							  aria-label="增加数量"
						  @tap="handleCartItemAdd(index)">
							  <view class="quantity-symbol" aria-hidden="true"><view class="quantity-symbol__line" /><view class="quantity-symbol__line quantity-symbol__line--vertical" /></view>
						 </button>
						</view>
					   </view>
							
					  </view>
					 </scroll-view>
				 </view>
				</template>
			</uv-popup>
			   <!-- 购物车详情popup -->
			<uv-toast ref="uToast"></uv-toast>
		</view>
		<!--轻提示-->
		<view class="loading" v-else>
			<image class="loading-background" src="/static/tavern/menu-background.jpg" mode="aspectFill" />
			<view class="loading-shade"></view>
			<view class="loading-content">
				<uv-loading-icon v-if="!needScan" color="#B52B3A" size=40 mode="circle" ></uv-loading-icon>
				<image v-if="needScan" class="scan-emblem" src="/static/tavern/crest.png" />
				<view v-if="needScan" class="scan-table-tip tavern-heading">赴一场微醺之约</view>
				<view v-if="needScan" class="scan-caption"><view>扫描桌上的二维码，酒单就为你打开。</view><view>也可以请服务员为你点单。</view></view>
				<button v-if="needScan" type="primary" class="locate-store-btn" @click="scanTableCode">扫描桌码点单</button>
			</view>
		<!-- 	<uv-toast ref="uToast"></uv-toast> -->
		</view>
	</layout>
</template>

<script setup>
import {
  ref,
  computed,
  nextTick,
  watch
} from 'vue'
import { useMainStore } from '@/store/store'
import { storeToRefs } from 'pinia'
import { onLoad,onShow ,onPullDownRefresh,onHide,onUnload} from '@dcloudio/uni-app'
import { formatDateTime,throttle } from '@/utils/util'
import {
	shopGetById,
  menuGoods
} from '@/api/goods'
import {
  menuAds
} from '@/api/market'
import { tableScan } from '@/api/table'
import { retryPendingDineOrders, retryTablePendingDineOrders, hasPendingDineOrder } from '@/utils/dine-order'
import { cartItemKey, ensureCartItemIds, dineCartKey } from '@/utils/cart'
import { arrangeMenuCategories } from '@/utils/menu-category'
import { resolveImageUrl, productThumbnailUrl, galleryThumbnailUrl, categoryThumbnailUrl } from '@/utils/image'
const main = useMainStore()
const { orderType,address, store,tableInfo } = storeToRefs(main)
const pageTitle = computed(() => store.value.name || '点单')
const text = ref('滚动通知')

const goods = ref([])
const failedThumbnails = ref({})
const failedCategories = ref({})
const detailImageIndex = ref(0)
const detailCoverImage = ref('')
const detailImageLoaded = ref({})
const detailImageFailed = ref({})
const detailPreviewFailed = ref({})
const detailRetry = ref(0)
const hasProductThumbnail = (id, image) => !!image && productThumbnailUrl(id, image) !== resolveImageUrl(image)
const detailPreviewUrl = img => img === detailCoverImage.value && hasProductThumbnail(good.value.id, img)
	? productThumbnailUrl(good.value.id, img) : galleryThumbnailUrl(good.value.id, img)
const thumbnailFailed = good => {
	failedThumbnails.value[good.id + ':' + good.image] = true
	console.warn('商品缩略图加载失败', good.id)
}
const categoryThumbnailFailed = category => {
	failedCategories.value[category.id + ':' + category.picUrl] = true
	console.warn('分类缩略图加载失败', category.id)
}
const retryDetailImage = index => { delete detailImageFailed.value[index]; detailRetry.value++ }
const previewOriginal = image => uni.previewImage({ current: resolveImageUrl(image), urls: [resolveImageUrl(image)] })
const searchKeyword = ref('')
const visibleGoods = computed(() => {
	const keyword = searchKeyword.value.toLowerCase()
	if (!keyword) return goods.value
	const categories = goods.value.map(item => ({ ...item, goodsList: item.goodsList.filter(product =>
		`${product.storeName || ''} ${product.storeInfo || ''} ${product.ingredients || ''}`.toLowerCase().includes(keyword)) }))
	return categories.filter(item => item.goodsList.length || (!item.isChild && categories.some(child => child.rootId === item.id && child.goodsList.length)))
})
const menuCategories = computed(() => visibleGoods.value.filter(item => !item.isChild))
const openMyOrders = () => uni.switchTab({ url: '/pages/order/order' })
const ads = ref([])
const loading = ref(true) 
const needScan = ref(false)
const currentCateId = ref(0)
const cateScrollTop = ref(0)
const menuScrollIntoView = ref('')
const cart = ref([])
const pendingOrder = ref(false)
const refreshPending = () => { pendingOrder.value = !!tableInfo.value?.sessionToken && hasPendingDineOrder(tableInfo.value.tableId, tableInfo.value.sessionToken) }
const retryCurrentPending = async () => {
  await retryTablePendingDineOrders(tableInfo.value.tableId, tableInfo.value.sessionToken)
  refreshPending()
}
const goodDetailModalVisible = ref(false)
const good= ref({})
const category = ref({})
const cartPopupVisible = ref(false)
const sizeCalcState = ref(false)
const newValue = ref([])
const shopAd = ref('')
const isCartShow = ref(true)
const popup = ref()
let scanVersion = 0
let scanCartKey = ''
let menuVersion = 0
let loadedMenuContext = ''
let menuInFlightContext = ''

// 弹窗成品图组：sliderImage 存成品图（逗号分隔），无图回退商品主图
const goodImageList = computed(() => {
	const list = (good.value.sliderImage || '').split(',').filter(Boolean)
	return list.length ? list : (good.value.image ? [good.value.image] : [])
})

const newkmUnit = computed(() => (param) =>{
  console.log('param:',param)
  return '10km'
})
const goodCartNum = computed(() => { //计算单个饮品添加到购物车的数量
	return (id) => cart.value.reduce((acc, cur) => {
		if (cur.id === id) {
			return acc += cur.number
		}
		return acc
	}, 0)
})
const menuCartNum = computed(() =>{
	return (id) => cart.value.reduce((acc, cur) => {
		if (goods.value.some(item => item.rootId === id && item.id === cur.cate_id)) {
			return acc += cur.number
		}
		return acc
	}, 0)
})
const getCartGoodsNumber = computed(() => { //计算购物车总数
	return cart.value.reduce((acc, cur) => acc + cur.number, 0)
})
const getCartGoodsPrice = computed(() =>{ //计算购物车总价
	let price = cart.value.reduce((acc, cur) => acc + cur.number * cur.price, 0);
	return parseFloat(price).toFixed(2);
})
const disabledPay = computed(() => { //是否达到起送价
	return orderType.value == 'takeout' && (getCartGoodsPrice < parseFloat(store.value.min_price)) ? true :
		false
})
const spread = computed(() => { //差多少元起送
	if (orderType.value != 'takeout') return
	return parseFloat((store.value.min_price - getCartGoodsPrice).toFixed(2))
})

// 监听自定义事件（需与 $off 使用同一引用）
const refreshMenuHandler = () => {
	console.log('refreshMenu1:',store.value.id)
	if (orderType.value == 'desk') {
		initDeskMenu()
		return
	}
	showScanGuide()
}
uni.$on('refreshMenu', refreshMenuHandler)
const submittedOrderHandler = () => { refreshCart(); refreshPending() }
uni.$on('dineOrderSubmitted', submittedOrderHandler)

onPullDownRefresh(() => {
	failedThumbnails.value = {}
	failedCategories.value = {}
	if (orderType.value == 'desk') {
		initDeskMenu()
		return
	}
	showScanGuide()
	uni.stopPullDownRefresh()
})
onLoad(async (option) => {
	uni.onNetworkStatusChange((res) => {
		if (res.isConnected) {
			retryPendingDineOrders()
		}
	})
	retryPendingDineOrders()
	if (!uni.getStorageSync('privacy-notice-read')) {
		uni.showModal({
			title: '隐私提示',
			content: '我们仅在点餐服务所必需的范围内处理您的信息，不强制授权手机号或关注公众号。',
			showCancel: false,
			complete: () => uni.setStorageSync('privacy-notice-read', true)
		})
	}
	const scanned = await handleScanEntry(option) || await handlePendingTableCode()
	if (scanned) {
		await initDeskMenu()
		return
	}
	if (orderType.value == 'desk' && tableInfo.value.shopId) {
		await initDeskMenu()
		return
	}
	showScanGuide()
})
onHide(() => {
	// 重新进入要重新计算页面高度，否则有问题
	sizeCalcState.value = false;
})
onShow(async () => {
	const scanned = await handlePendingTableCode()
	if (scanned) {
		await initDeskMenu()
		return
	}
	if (orderType.value == 'desk' && tableInfo.value.shopId && (store.value.id != tableInfo.value.shopId || !goods.value.length)) {
		await initDeskMenu()
	} else if (orderType.value != 'desk' || !tableInfo.value.shopId) {
		showScanGuide()
	}
	refreshCart()
	refreshPending()
	shopAd.value = uni.getStorageSync('shopAd')
})
onUnload(() => {
	uni.$off('refreshMenu', refreshMenuHandler)
	uni.$off('dineOrderSubmitted', submittedOrderHandler)
})

const resetMenuScroll = () => { sizeCalcState.value = false; cateScrollTop.value = 0 }
const clearSearch = () => { searchKeyword.value = ''; resetMenuScroll() }
const in_array = (search, array) => {
	for (var i in array) {
		if (array[i] == search) {
			return true;
		}
	}
	return false;
}
const uToast = ref()
const showScanGuide = () => {
	menuVersion += 1
	menuInFlightContext = ''
	goods.value = []
	loadedMenuContext = ''
	needScan.value = true
	loading.value = false
}

const scanTableCode = () => {
	uni.scanCode({
		onlyFromCamera: true,
		success: async ({ result, path }) => {
			const qrCode = path || result
			if (!qrCode) return uni.showToast({ title: '未识别到桌码，请重新扫描', icon: 'none' })
			uni.setStorageSync('pendingTableQrCode', qrCode)
			const scanned = await handlePendingTableCode()
			if (!scanned) return
			await initDeskMenu()
		},
		fail: ({ errMsg = '' }) => {
			if (!/cancel/i.test(errMsg)) uni.showToast({ title: '扫码失败，请检查相机权限后重试', icon: 'none' })
		},
	})
}
const refreshCart = () =>{
	if (!dineCartKey(main)) { cart.value = []; return }
	if (goods.value && goods.value.length > 0) {
		let newGoods = goods.value;
		cart.value = [];
		let newCart = uni.getStorageSync(dineCartKey(main)) || [];
		let tmpCart = [];
		if (newCart) {
			for (let i in newCart) {
				for (let ii in newGoods) {
					for (let iii in newGoods[ii].goodsList) {
						if (newCart[i].id == newGoods[ii].goodsList[iii].id) {
							tmpCart.push(newCart[i]);
						}
					}
				}
			}
		cart.value = ensureCartItemIds(tmpCart);
		uni.setStorageSync(dineCartKey(main), JSON.parse(JSON.stringify(cart.value)))
			cartPopupVisible.value = false;
		}
	}
}
let previousCartContext = dineCartKey(main)
watch(() => dineCartKey(main), key => {
  if (key && previousCartContext && key !== previousCartContext) {
    uni.removeStorageSync(previousCartContext)
    menuVersion++
    menuInFlightContext = ''
    goods.value = []
    loadedMenuContext = ''
  }
  if (key) previousCartContext = key
  cart.value = []
  refreshPending()
  goodDetailModalVisible.value = false
  refreshCart()
}, { flush: 'sync' })
const  getAds = async(shop_id) =>{
	let data = await menuAds({
		shop_id: shop_id ? shop_id : 0
	});
	if (data) {
		ads.value = data;
	}
}
const initDeskMenu = async () => {
	const shopId = tableInfo.value.shopId
	if (!shopId) {
		uni.showToast({ title: '桌码未关联门店，请联系店员', icon: 'none' })
		return
	}
	const currentContext = dineCartKey(main)
	if (currentContext && menuInFlightContext === currentContext) return
	const version = ++menuVersion
	menuInFlightContext = currentContext
	const keepMenu = !!currentContext && loadedMenuContext === currentContext && goods.value.length > 0
	loading.value = !keepMenu
	needScan.value = false
	try {
		const [shop, mygoods] = await Promise.all([shopGetById(shopId), menuGoods({ shopId })])
		if (version !== menuVersion) return
		if (!shop || !shop.id || String(shop.id) !== String(shopId)) {
			uni.showToast({ title: keepMenu ? '刷新失败，商品可能不是最新' : '门店信息获取失败，请重试', icon: 'none' })
			return
		}
		shop.notice = shop.status == 1 ? shop.notice : '店铺营业时间为:' + formatDateTime(shop.startTime,'hh:mm')+' - '+formatDateTime(shop.endTime,'hh:mm') + '，不在营业时间内无法下单'
		main.SET_STORE(shop)
		getAds(shop.id)
		goods.value = arrangeMenuCategories(mygoods || [])
		loadedMenuContext = currentContext
		if (!keepMenu || !goods.value.some(item => item.id === currentCateId.value)) {
			currentCateId.value = goods.value[0]?.id || 0
			cateScrollTop.value = 0
		}
		sizeCalcState.value = false
		refreshCart()
	} catch (e) {
		if (version === menuVersion) uni.showToast({ title: keepMenu ? '刷新失败，商品可能不是最新' : '点单数据加载失败，请重试', icon: 'none' })
	} finally {
		if (version === menuVersion) {
			menuInFlightContext = ''
			loading.value = false
			uni.stopPullDownRefresh()
		}
	}
}
const takout = (force = false) => {
	if (orderType.value == 'takeout' && force == false) return
	uni.showToast({ title: '当前仅支持扫码堂食点单', icon: 'none' })
}
/**
 * 扫桌码进入：小程序码 scene=t=<qrToken>，H5 链接 ?qrToken=
 */
const handleScanEntry = async (option = {}) => {
	if (!['scene', 'qrToken', 'qrCode'].some(key => Object.prototype.hasOwnProperty.call(option, key))) return false
	const version = ++scanVersion
	const previousCartKey = dineCartKey(main) || scanCartKey
	scanCartKey = previousCartKey
	// 新扫码必须重新绑定；失败时不能继续向缓存中的旧桌点单。
	uni.removeStorageSync('pendingTableQrCode')
	main.CLEAR_TABLE_INFO()
	main.SET_STORE({})
	goodDetailModalVisible.value = false
	showScanGuide()
	let errorMessage = '桌码格式无效，请重新扫描'
	try {
		let qrToken = ''
		// #ifdef MP-WEIXIN
		if (option.scene) {
			const scene = decodeURIComponent(option.scene)
			if (scene.indexOf('t=') === 0) {
				qrToken = scene.substring(2)
			}
		}
		// #endif
		if (!qrToken && option.qrToken) qrToken = decodeURIComponent(option.qrToken)
		if (!qrToken && option.qrCode) {
			const qrCode = decodeURIComponent(option.qrCode)
			const tokenMatch = qrCode.match(/(?:^|[?&])(?:scene|qrToken|t)=([^&#]+)/)
			qrToken = (tokenMatch ? decodeURIComponent(tokenMatch[1]) : qrCode).replace(/^t=/, '')
		}
		if (!qrToken) throw new Error('桌码内容无效')
		errorMessage = '桌码校验失败，请检查网络连接后重试'
		const table = await tableScan(qrToken)
		if (version !== scanVersion) return false
		if (table && table.tableId && table.shopId && table.sessionToken) {
			main.SET_TABLE_INFO(table)
			if (previousCartKey && previousCartKey !== dineCartKey(main)) uni.removeStorageSync(previousCartKey)
			scanCartKey = ''
			return true
		}
		errorMessage = '桌台信息不完整，请联系店员'
		throw new Error('桌台信息无效')
	} catch (e) {
		if (version === scanVersion && previousCartKey) uni.removeStorageSync(previousCartKey)
		if (version === scanVersion) scanCartKey = ''
		if (version === scanVersion) uni.showToast({ title: e?.data?.msg || e?.msg || errorMessage, icon: 'none' })
	}
	return false
}
const handlePendingTableCode = async () => {
	const qrCode = uni.getStorageSync('pendingTableQrCode')
	if (!qrCode) return false
	uni.removeStorageSync('pendingTableQrCode')
	return handleScanEntry({ qrCode })
}
const exitTable = () => {
	uni.showModal({
		title: '提示',
		content: '确定退出桌台模式么',
		success: ({
			confirm
		}) => {
			if (confirm) {
				const key = dineCartKey(main)
				if (key) uni.removeStorageSync(key)
				main.CLEAR_TABLE_INFO()
			}
		}
	})
}
const handleMenuTap = (id) => { //点击菜单项事件
	if (!sizeCalcState.value) {
		calcSize()
	}

	currentCateId.value = id
	nextTick(() => cateScrollTop.value = visibleGoods.value.find(item => item.id == id)?.top || 0)
}
const handleGoodsScroll = throttle(({ detail }) => { //商品列表滚动事件（节流，减轻分类联动开销）
	if (!sizeCalcState.value) {
		calcSize()
	}
	const {
		scrollTop
	} = detail
	let tabs = visibleGoods.value.filter(item => item.top <= scrollTop).reverse()
	if (tabs.length > 0) {
		currentCateId.value = tabs[0].rootId
	}
}, 100)
const calcSize = () => {
	let h = 10
	let view = uni.createSelectorQuery().select('#ads')
	if (view) {
		view.fields({
			size: true
		}, data => {
			if (data) {
				h += Math.floor(data.height)
			}
		}).exec()
	}
	visibleGoods.value.forEach(item => {
		let view = uni.createSelectorQuery().select(`#cate-${item.id}`)
		view.fields({
			size: true
		}, data => {
			if (!data) return
			item.top = h
			h += data.height
			item.bottom = h
		}).exec()
	})
	sizeCalcState.value = true
}
const handleAddToCart = (cate, newGood, num) =>{ //添加到购物车
	const index = cart.value.findIndex(item => {
		if (newGood) {
			return (item.id === newGood.id) && (item.valueStr === good.value.valueStr)
				&& ((item.itemRemark || '') === (newGood.itemRemark || ''))
		} else {
			return item.id === newGood.id
		}
	})
	if (index > -1) {
		cart.value[index].number += num
	} else {
		cart.value.push({
			cartItemId: `${Date.now()}-${Math.random().toString(36).slice(2)}`,
			id: newGood.id,
			cate_id: cate.id,
			name: newGood.storeName,
			price: newGood.price,
			number: num,
			image: newGood.image,
			valueStr: good.value.valueStr,
			itemRemark: newGood.itemRemark || ''
		})
	}
	uni.setStorageSync(dineCartKey(main), JSON.parse(JSON.stringify(cart.value)))
}
const handleReduceFromCart = (item, good) => {
	const index = cart.value.findIndex(item => cartItemKey(item) === cartItemKey(good))
	if (index < 0) return
	cart.value[index].number -= 1
	if (cart.value[index].number <= 0) {
		cart.value.splice(index, 1)
	}
	uni.setStorageSync(dineCartKey(main), JSON.parse(JSON.stringify(cart.value)))
}
const showGoodDetailModal = (item, newGood) => {
	detailImageIndex.value = 0
	detailCoverImage.value = newGood.image
	detailImageLoaded.value = {}
	detailImageFailed.value = {}
	detailPreviewFailed.value = {}
	isCartShow.value = true
	good.value = JSON.parse(JSON.stringify({
		...newGood,
		number: 1,
		itemRemark: ''
	}))
	category.value = JSON.parse(JSON.stringify(item))
	goodDetailModalVisible.value = true;
	console.log('goodDetailModalVisible:',goodDetailModalVisible.value)
	changePropertyDefault(0, 0,true);
}
const closeGoodDetailModal = () => { //关闭饮品详情模态框
	goodDetailModalVisible.value = false
    category.value = {}
	good.value = {}
}
const changePropertyDefault = (index, key, isDefault) => { //改变默认属性值
	let valueStr = ''
	console.log('good:',good.value)
	if(isDefault){
		newValue.value = []
		for(let i = 0;i < good.value.productAttr.length;i++){
			newValue.value[i] = good.value.productAttr[i].attrValueArr[0]
		}

		//valueStr = newValue.value.join(',')

	}else{
		newValue.value[index] = good.value.productAttr[index].attrValueArr[key]
		//valueStr = newValue.value.join(',')
	}
	
	valueStr = newValue.value.join(',')
	let productValue = good.value.productValue[valueStr]
	if(!productValue) {
		let skukey = JSON.parse(JSON.stringify(newValue.value))
		skukey.sort((a, b) => a.localeCompare(b))
		//console.log('skukey:',skukey)
		valueStr = skukey.join(',')
		productValue = good.value.productValue[valueStr]
	}

	
	//let productValue = good.value.productValue[valueStr]
	good.value.number = 1;
	good.value.price = parseFloat(productValue.price).toFixed(2);
	good.value.image = productValue.image ? productValue.image : good.value.image;
	good.value.valueStr = valueStr

}
const handlePropertyAdd = () => {
	good.value.number += 1
}
const handlePropertyReduce = () => {
	if (good.value.number === 1) return
	good.value.number -= 1
}
const handleAddToCartInModal = () => {
	good.value.itemRemark = (good.value.itemRemark || '').trim()
	handleAddToCart(category.value, good.value, good.value.number)
	closeGoodDetailModal()
}
const openCartPopup = () => { //打开/关闭购物车列表popup
	popup.value.open()
}
const handleCartClear = () => { //清空购物车
	uni.showModal({
		title: '提示',
		content: '确定清空购物车么',
		success: ({
			confirm
		}) => {
			if (confirm) {
				popup.value.close()
				cart.value = []
				uni.setStorageSync(dineCartKey(main), JSON.parse(JSON.stringify(cart.value)))
			}
		}
	})
}
const handleCartItemAdd = (index) => {
	cart.value[index].number += 1
	uni.setStorageSync(dineCartKey(main), JSON.parse(JSON.stringify(cart.value)))
}
const handleCartItemReduce = (index) => {
	if (cart.value[index].number === 1) {
		cart.value.splice(index, 1)
	} else {
		cart.value[index].number -= 1
	}
	if (!cart.value.length) {
		cartPopupVisible.value = false
	}
	uni.setStorageSync(dineCartKey(main), JSON.parse(JSON.stringify(cart.value)))
}
const toPay = () => {
	if (orderType.value == 'desk') {
		if (!tableInfo.value || !tableInfo.value.tableId) {
			uToast.value.show({ message: '请先扫描桌码', type: 'error' })
			return
		}
		uni.setStorageSync(dineCartKey(main), JSON.parse(JSON.stringify(cart.value)))
		uni.navigateTo({ url: '/pages-checkout/dine/dine' })
		return
	}

	uToast.value.show({ message: '请扫描桌码后点单', type: 'error' })
}

</script>

<style lang="scss" scoped>
// 点餐页局部 token（与 uni.scss 全局变量配合）
$menu-nav-height: 140rpx;
$menu-sidebar-width: 200rpx;
$menu-radius-sm: 8rpx;
$menu-radius-pill: 38rpx;
$menu-radius-cart: 48rpx;
$menu-good-image-size: 160rpx;
$menu-control-size-sm: 44rpx;
$menu-control-size: 46rpx;
$menu-list-bottom-space: 200rpx;
$menu-cart-height: 96rpx;
$menu-cart-popup-max-height: 60vh;
$menu-cart-list-bottom: 156rpx;
$menu-cart-price-offset: 120rpx;
$menu-sold-out-bg: $bg-color-grey;
$menu-secondary-color: $text-color-assist;
$menu-shadow-cart: 0 0 20rpx rgba(0, 0, 0, 0.2);
$menu-dot-size: 34rpx;
$menu-badge-size: 36rpx;
$menu-tag-size: 40rpx;
$menu-font-menu: 26rpx;
$menu-gap-sm: 10rpx;
$menu-gap-base: 20rpx;
$menu-divider-height: 2rpx;

@mixin text-ellipsis {
	overflow: hidden;
	text-overflow: ellipsis;
	white-space: nowrap;
}

@mixin quantity-control($size) {
	.btn,
	.number {
		width: $size;
		height: $size;
		line-height: $size;
		text-align: center;
	}

	.btn {
		padding: 0;
		border-radius: $border-radius-circle;
	}
}

@mixin list-divider {
	&::after {
		content: '';
		position: absolute;
		bottom: 0;
		left: 0;
		width: 100%;
		height: $menu-divider-height;
		background-color: $border-color;
		transform: scaleY(0.6);
	}
}

/* #ifdef H5 */
page {
	height: auto;
	min-height: 100%;
}
/* #endif */

.container {
	--menu-control-size-sm: #{$menu-control-size-sm};
	--menu-control-size: #{$menu-control-size};
	--menu-cart-popup-max-height: #{$menu-cart-popup-max-height};

	overflow: hidden;
	position: relative;
}

.loading {
	width: 100%;
	height: 100%;
	display: flex;
	align-items: center;
	justify-content: center;

	image {
		width: 260rpx;
		height: 260rpx;
		position: relative;
		margin-top: -200rpx;
		/* #ifdef h5 */
		margin-top: 0;
		/* #endif */
	}
}

.main {
	width: 100%;
	height: 100%;
	position: relative;
}

.nav {
	width: 100%;
	height: $menu-nav-height;
	display: flex;
	flex-direction: column;

	.header {
		width: 100%;
		height: $menu-nav-height;
		display: flex;
		align-items: center;
		justify-content: space-between;
		padding: $spacing-row-base;
		background-color: $bg-page;

		.left {
			flex: 1;
			display: flex;
			flex-direction: column;

			.store-location {
				display: flex;
				align-items: center;
				justify-content: flex-start;
				font-size: $font-size-sm;
				color: $text-color-assist;

				.iconfont {
					display: table-cell;
					vertical-align: middle;
					line-height: 100%;
					color: $color-primary;
				}
			}
		}

		.right {
			display: flex;
			align-items: center;
			padding: 0 $menu-radius-pill;
			font-size: $font-size-sm;
			color: $text-color-assist;
			background-color: $bg-color-grey;
			border-radius: $menu-radius-pill;

			.dinein,
			.takeout {
				position: relative;
				display: flex;
				align-items: center;

				&.active {
					padding: 14rpx $menu-radius-pill;
					color: $color-on-primary;
					background-color: $color-primary;
					border-radius: $menu-radius-pill;
				}
			}

			.takeout {
				flex: 1;
				height: 100%;
				margin-left: $spacing-row-base;
				padding: 14rpx 0;
			}

			.dinein.active {
				margin-left: -$menu-radius-pill;
			}

			.takeout.active {
				margin-right: -$menu-radius-pill;
			}
		}
	}
}
	
.content {
	width: 100%;
	height: calc(100vh - 212rpx);
	/* #ifdef H5 */
	height: calc(100vh - 212rpx - 188rpx);
	/* #endif */
	display: flex;

	.menus {
		width: $menu-sidebar-width;
		height: 100%;
		overflow: hidden;
		background-color: $bg-color-grey;

		.wrapper {
			width: 100%;
			height: 100%;

			.menu {
				position: relative;
				display: flex;
				align-items: center;
				justify-content: flex-start;
				padding: $spacing-row-lg $spacing-row-base;
				font-size: $menu-font-menu;
				color: $text-color-assist;

				&.current {
					color: $text-color-base;
					background-color: $bg-color;
				}

				.dot {
					position: absolute;
					top: 16rpx;
					right: $menu-gap-sm;
					width: $menu-dot-size;
					height: $menu-dot-size;
					font-size: 22rpx;
					line-height: $menu-dot-size;
					text-align: center;
					color: $color-on-primary;
					background-color: $color-primary;
					border-radius: $border-radius-circle;
				}

				&:last-child {
					margin-bottom: $menu-list-bottom-space;
				}
			}
		}
	}

	.goods {
		flex: 1;
		height: 100%;
		overflow: hidden;
		background-color: $bg-page;

		.wrapper {
			width: 100%;
			height: 100%;
			padding: $spacing-row-base;

			.ads {
				height: calc(300 / 550 * 510rpx);

				image {
					width: 100%;
					height: 100%;
					border-radius: $menu-radius-sm;
				}
			}

			.list {
				width: 100%;
				font-size: $font-size-base;

				.category {
					width: 100%;

					.title {
						display: flex;
						align-items: center;
						padding: $spacing-row-lg 0;
						color: $text-color-base;

						.icon {
							width: 38rpx;
							height: 38rpx;
							margin-left: $menu-gap-sm;
						}
					}

					&:last-child {
						margin-bottom: $menu-list-bottom-space;
					}

					.items {
						display: flex;
						flex-direction: column;

						.good {
							display: flex;
							align-items: center;
							padding: 15rpx 0;

							.image {
								width: $menu-good-image-size;
								height: $menu-good-image-size;
								margin-right: $spacing-row-base;
								border-radius: $menu-radius-sm;
							}

							.right {
								flex: 1;
								display: flex;
								flex-direction: column;
								align-items: flex-start;
								justify-content: space-between;
								height: $menu-good-image-size;
								padding-right: 14rpx;
								overflow: hidden;

								.name {
									width: 100%;
									margin-bottom: $menu-gap-sm;
									font-size: $font-size-base;
									@include text-ellipsis;
								}

								.tips {
									width: 100%;
									height: 40rpx;
									margin-bottom: $menu-gap-sm;
									font-size: $font-size-sm;
									line-height: 40rpx;
									color: $text-color-assist;
									@include text-ellipsis;
								}

								.price_and_action {
									display: flex;
									align-items: center;
									justify-content: space-between;
									width: 100%;

									.price {
										font-size: $font-size-base;
										font-weight: 600;
									}

									.btn-group {
										position: relative;
										display: flex;
										align-items: center;
										justify-content: space-between;

										.btn {
											box-sizing: border-box;
											height: var(--menu-control-size-sm);
											padding: 0 $spacing-row-base;
											font-size: $font-size-sm;
											line-height: var(--menu-control-size-sm);

											&.property_btn {
												border-radius: 24rpx;
											}

											&.add_btn,
											&.reduce_btn {
												width: var(--menu-control-size-sm);
												padding: 0;
												border-radius: var(--menu-control-size-sm);
											}
										}

										.dot {
											position: absolute;
											top: -10rpx;
											right: -12rpx;
											width: $menu-badge-size;
											height: $menu-badge-size;
											font-size: $font-size-sm;
											line-height: $menu-badge-size;
											text-align: center;
											color: $color-primary;
											background-color: $bg-color;
											border: 1px solid $color-primary;
											border-radius: $border-radius-circle;
										}

										//@include quantity-control(var(--menu-control-size-sm));
									}
								}
							}
						}
					}
				}
			}
		}
	}
}
	
.good-detail-modal {
	display: flex;
	flex-direction: column;
	width: 100%;
	height: 100%;

	:deep(.modal-box) {
		background-color: $bg-page;
	}

	.product-detail-panel {
		position: relative;
		display: flex;
		flex-direction: column;
		height: 80vh;
		overflow: hidden;
		border-radius: 12rpx;
	}

	.cover {
		flex-shrink: 0;
		display: flex;
		align-items: center;
		justify-content: center;
		height: 20rpx;

		.btn-group {
			position: absolute;
			top: 0;
			right: $menu-gap-sm;
			z-index: 210;
			display: flex;
			align-items: center;
			justify-content: space-around;

			image {
				width: $img-size-lg;
				height: $img-size-lg;
			}
		}
	}

	.detail {
		position: relative;
		flex: 1;
		width: 100%;
		height: 0;
		min-height: 0;

		.image {
			display: flex;
			align-items: center;
			justify-content: center;

			.image-swiper {
				width: 260rpx;
				height: 260rpx;

				image {
					width: 100%;
					height: 100%;
				}
			}
		}

		.wrapper {
			width: 100%;
			padding-bottom: 24rpx;

			.basic {
				display: flex;
				flex-direction: column;
				padding: 0 $spacing-row-base $spacing-row-lg;

				.name {
					margin-bottom: $menu-gap-sm;
					font-size: $font-size-base;
					color: $text-color-base;
				}

				.tips {
					font-size: $font-size-sm;
					color: $text-color-assist;
				}
			}

			.properties {
				display: flex;
				flex-direction: column;
				width: 100%;
				padding: $menu-gap-sm $spacing-row-lg 0;
				border-top: $menu-divider-height solid $bg-color-grey;

				.property {
					display: flex;
					flex-direction: column;
					width: 100%;
					margin-bottom: $spacing-row-lg;

					.title {
						display: flex;
						align-items: center;
						justify-content: flex-start;
						width: 100%;
						margin-bottom: $spacing-row-base;

						.name {
							margin-right: $spacing-row-base;
							font-size: $menu-font-menu;
							color: $text-color-base;
						}

						.desc {
							flex: 1;
							font-size: $font-size-sm;
							color: $color-primary;
							@include text-ellipsis;
						}
					}

					.values {
						display: flex;
						flex-wrap: wrap;
						width: 100%;

						.value {
							margin-right: $spacing-col-base;
							margin-bottom: $spacing-col-base;
							padding: $spacing-col-base $spacing-row-lg;
							font-size: $menu-font-menu;
							color: $text-color-assist;
							background-color: $bg-color-grey;
							border-radius: $menu-radius-sm;

							&.default {
								color: $color-on-primary;
								background-color: $color-primary;
							}
						}
					}
				}
			}

			.product-remark {
				display: flex;
				flex-direction: column;
				width: 100%;
				padding: $menu-gap-sm $spacing-row-lg 0;
				border-top: $menu-divider-height solid $bg-color-grey;

				.title {
					display: flex;
					align-items: center;
					margin-bottom: $spacing-row-base;

					.name {
						font-size: $menu-font-menu;
						color: $text-color-base;
					}
				}

				.remark-input {
					box-sizing: border-box;
					width: 100%;
					height: 88rpx;
					min-height: 44px;
					margin-top: $spacing-col-base;
					padding: 0 $spacing-row-lg;
					font-size: $font-size-sm;
					color: $text-color-base;
					background-color: $bg-color-grey;
					border-radius: $menu-radius-sm;
				}
			}

			.remark-placeholder {
				color: $text-color-assist;
			}
		}
	}

	.action {
		display: flex;
		flex-shrink: 0;
		align-items: center;
		justify-content: space-between;
		height: 120rpx;
		padding: 0 26rpx;
		background-color: $bg-color-grey;

		.left {
			flex: 1;
			display: flex;
			flex-direction: column;
			justify-content: center;
			margin-right: $spacing-row-base;
			overflow: hidden;

			.price {
				font-size: $font-size-lg;
				color: $text-color-base;
			}

			.props {
				width: 100%;
				font-size: $font-size-sm;
				color: $text-color-assist;
				@include text-ellipsis;
			}
		}

		.btn-group {
			display: flex;
			align-items: center;
			justify-content: space-around;

			.btn {
				font-size: $font-size-base;
			}

			@include quantity-control(var(--menu-control-size-sm));
		}
	}

	.add-to-cart-btn {
		display: flex;
		flex-shrink: 0;
		align-items: center;
		justify-content: center;
		height: 80rpx;
		font-size: $font-size-base;
		color: $color-on-primary;
		background-color: $color-primary;
		border-radius: 0 0 $border-radius-lg $border-radius-lg;
	}
}
	
.cart-box {
	position: fixed;
	bottom: $spacing-row-lg;
	/* #ifdef H5 */
	bottom: var(--window-bottom);
	/* #endif */
	left: $spacing-row-lg;
	right: $spacing-row-lg;
	z-index: 9999;
	display: flex;
	align-items: center;
	justify-content: space-between;
	height: $menu-cart-height;
	background-color: $bg-page;
	border-radius: $menu-radius-cart;
	box-shadow: $menu-shadow-cart;

	.cart-img {
		position: relative;
		width: $menu-cart-height;
		height: $menu-cart-height;
		margin-top: calc(-1 * #{$menu-cart-height} / 2);
	}

	.pay-btn {
		display: flex;
		align-items: center;
		height: 100%;
		padding: 0 $spacing-row-lg;
		font-size: $font-size-base;
		color: $color-on-primary;
		border-radius: 0 50rpx 50rpx 0;
	}

	.mark {
		position: relative;
		margin-right: $spacing-row-lg;
		padding-left: 46rpx;

		.tag {
			position: absolute;
			top: -50rpx;
			right: -10rpx;
			display: flex;
			align-items: center;
			justify-content: center;
			width: $menu-tag-size;
			height: $menu-tag-size;
			padding: 4rpx;
			font-size: $font-size-sm;
			color: $color-on-primary;
			background-color: $color-primary;
			border-radius: $border-radius-circle;
			opacity: 0.9;
		}
	}

	.price {
		flex: 1;
		color: $text-color-base;
	}
}

.cart-popup {
	background-color: $bg-page;

	:deep(.uv-popup__content) {
		background-color: $bg-page;
	}

	.top {
		padding: $menu-gap-sm $spacing-row-lg;
		font-size: $font-size-sm;
		text-align: right;
		color: $text-color-base;
		background-color: $bg-page;
	}

	.cart-list {
		width: 100%;
		min-height: 1vh;
		max-height: var(--menu-cart-popup-max-height);
		overflow: hidden;
		background-color: $bg-page;

		.wrapper {
			display: flex;
			flex-direction: column;
			height: 100%;
			padding: 0 $spacing-row-lg;
			margin-bottom: $menu-cart-list-bottom;

			.item {
				position: relative;
				display: flex;
				align-items: center;
				justify-content: space-between;
				padding: $spacing-row-lg 0;
				@include list-divider;

				.left {
					flex: 1;
					display: flex;
					flex-direction: column;
					margin-right: $spacing-row-lg;
					overflow: hidden;

					.name {
						font-size: $font-size-sm;
						color: $text-color-base;
					}

					.props {
						font-size: $font-size-sm;
						color: $text-color-assist;
						@include text-ellipsis;
					}
				}

				.center {
					margin-right: $menu-cart-price-offset;
					font-size: $font-size-base;
					color: $text-color-base;
				}

				.right {
					display: flex;
					align-items: center;
					justify-content: space-between;
					@include quantity-control(var(--menu-control-size));

					.btn {
						font-size: $font-size-base;
					}
				}
			}
		}
	}
}

// 页面级工具类
// 头部"退出桌台"按钮（原堂食桌台条样式收敛）
.table-exit-btn {
	padding: 6rpx $menu-gap-base;
	font-size: $font-size-sm;
	color: $color-primary;
	border: 0;
	border-radius: 8rpx;
}

.bottom-spacer {
	height: 110rpx;
}

.locate-store-btn {
	margin: 0;
	flex-shrink: 0;
}

.background-grey {
	padding: 15rpx !important;
	background-color: $menu-sold-out-bg;
}

/* 深色酒吧点单主题：保留既有商品、分类和购物车数据结构 */
page {
	background: $bg-page;
}

:deep(.uv-navbar) {
	background: $bg-page !important;
}

:deep(.uv-navbar__content) {
	background: $bg-page !important;
}

:deep(.uv-navbar__content__title),
:deep(.uv-navbar__content__left__text) {
	color: $text-color-base !important;
	font-family: $font-body;
	font-size: 28rpx !important;
	font-weight: 600;
}

.main {
	background: $bg-page;
	color: $text-color-base;
	font-family: $font-body;

	.nav {
		height: 248rpx;
		background: $bg-page;

		.header {
			height: 112rpx;
			padding: 16rpx 32rpx 8rpx;
			background: transparent;
		}

		.store-header-img {
			display: none;
		}

		.store-location {
			font-size: 22rpx;
			color: $text-color-assist;
		}

		.right {
			padding: 0;
			background: transparent;
		}

		.dinein {
			padding: 10rpx 24rpx;
			border: 1rpx solid $border-color-strong;
			border-radius: 30rpx;
			background: $bg-page;
			color: $text-color-base;
		}
	}

	.store-detail-row {
		display: flex;
		align-items: center;
		justify-content: space-between;
		height: 56rpx;
		padding: 0 32rpx;
		font-size: 22rpx;
		color: $text-color-assist;

		.store-detail-more {
			display: flex;
			align-items: center;
			color: $text-color-assist;

			.iconfont {
				margin-left: 6rpx;
				font-size: 20rpx;
			}
		}
	}

	.content {
		background: $bg-page;

		.menus {
			width: 142rpx;
			background: $bg-page;

			/* 隐藏分类栏滚动条 */
			&::-webkit-scrollbar,
			:deep(::-webkit-scrollbar) {
				display: none;
				width: 0;
				height: 0;
				background: transparent;
			}

			.wrapper .menu {
				justify-content: center;
				margin: 4rpx 10rpx;
				padding: 26rpx 8rpx;
				font-size: 22rpx;
				color: $text-color-assist;
				border-radius: 12rpx;
				transition: background-color 0.25s ease, color 0.25s ease, box-shadow 0.25s ease;

				&.current {
					font-weight: 600;
					color: $color-on-primary;
					background: $color-primary-gradient;
					box-shadow: 0 2rpx 10rpx rgba(0, 0, 0, 0.35);
				}
			}
		}

		.goods {
			background: $bg-page;

			.wrapper {
				padding: 0 16rpx 160rpx;

				.category .title {
					padding: 22rpx 0 16rpx;
					font-size: 24rpx;
					font-weight: 600;
					color: $text-color-base;
					&.subcategory-title {
						font-size: 22rpx;
						padding-left: 16rpx;
						border-left: 4rpx solid #713039;
					}

					.icon {
						display: none;
					}
				}

				.list .category .items .good {
					margin: 0 0 20rpx;
					padding: 0;
					background: transparent;

					.image {
						width: 140rpx;
						height: 170rpx;
						margin-right: 18rpx;
						border-radius: 8rpx;
					}

					.right {
						height: auto;
						min-height: 170rpx;
						padding-right: 0;

						.name {
							margin-bottom: 4rpx;
							font-size: 28rpx;
							white-space: normal;
							font-weight: 600;
							color: $text-color-base;
						}

						.tips {
							height: auto;
							margin-bottom: 4rpx;
							font-size: 21rpx;
							line-height: 1.6;
							color: $text-color-assist;
						}

						.price {
							font-size: 32rpx;
							font-weight: 600;
							color: $color-primary;
						}

						.btn-group .btn.property_btn {
							display: flex;
							align-items: center;
							justify-content: center;
							width: 22px;
							height: 22px;
							min-width: 22px;
							min-height: 22px;
							padding: 0;
							font-family: Arial, sans-serif;
							font-size: 16px;
							font-weight: 400;
							line-height: 1;
							letter-spacing: 0;
							text-align: center;
							color: $text-color-base;
							background: $color-burgundy;
							border: 1rpx solid #8B3537;
							border-radius: 50%;
						}
					}
				}
			}
		}
	}

	.cart-box {
		background: $bg-color;
		box-shadow: 0 -4rpx 18rpx rgba(0, 0, 0, 0.28);

		.price {
			color: $color-primary;
		}

		.pay-btn {
			background: $color-primary;
			color: $color-on-primary;
		}
	}

	.closed-tag {
		position: fixed;
		bottom: 200rpx;
		left: 50%;
		z-index: 999;
		padding: 12rpx 36rpx;
		font-size: 24rpx;
		letter-spacing: 2rpx;
		color: $color-warning;
		background: rgba(20, 20, 20, 0.85);
		border: 1rpx solid $border-color-strong;
		border-radius: 34rpx;
		transform: translateX(-50%);
	}
}
.container .main {
	height: calc(100vh - var(--window-top, 0px) - var(--window-bottom, 0px) - 44px - var(--status-bar-height, 0px));
	position: relative;
	display: flex;
	flex-direction: column;
}
.container .main .nav { height: auto; flex-shrink: 0; padding: 0 24rpx 20rpx; border-bottom: 1rpx solid $border-color; }
.container .main .nav .header { height: auto; min-height: 100rpx; padding: 16rpx 0; }
.menu-background { position: absolute; top: 0; left: 0; width: 100%; height: 100%; pointer-events: none; }
.container .main .nav,
.container .main .content { position: relative; background: rgba(12, 10, 10, 0.72); }
.container .main .content .menus { background: rgba(12, 10, 10, 0.34); }
.container .main .content .goods { background: transparent; }
.menu-brand { display: flex; align-items: center; gap: 18rpx; }
.menu-logo { width: 82rpx; height: 112rpx; flex-shrink: 0; margin-left: auto; margin-right: 24rpx; }
.menu-heading { display: block; margin-top: 8rpx; font-size: 40rpx; }
.container .nav .header .right { padding: 0; border: 1rpx solid $border-color; border-radius: 8rpx; background: transparent; }
.table-exit-btn { min-height: 44px; display: flex; align-items: center; padding: 0 18rpx; font-size: 22rpx; color: $text-color-assist; }
.menu-table { display: flex; align-items: center; gap: 16rpx; color: $text-color-assist; font-size: 22rpx; margin-bottom: 20rpx; }
.menu-table__badge { padding: 7rpx 14rpx; border: 1rpx solid $border-color-strong; color: $text-color-base; border-radius: 6rpx; background: $color-primary-bg; }
.menu-search { display: flex; align-items: center; gap: 12rpx; min-height: 44px; padding: 0 20rpx; background: $bg-color; border: 1rpx solid $border-color; border-radius: 10rpx; }
.menu-search__symbol { font-size: 36rpx; color: $text-color-assist; }
.menu-search input { flex: 1; min-width: 0; height: 80rpx; font-size: 25rpx; }
.menu-search button { flex-shrink: 0; min-height: 44px; margin: 0; padding: 0 10rpx; line-height: 80rpx; font-size: 22rpx; color: $text-color-assist; background: transparent; }
.menu-search button::after { border: 0; }
.container .main .content { flex: 1; height: auto; min-height: 0; }
.container .content .menus { width: 170rpx; flex-shrink: 0; border-right: 1rpx solid $border-color-light; }
.container .content .menus .wrapper .menu { min-height: max(100rpx, 44px); padding: 24rpx 20rpx; font-family: $font-body; font-size: 24rpx; line-height: 1.6; }
.container .content .menus .wrapper .menu.current { border-left: 5rpx solid #B52B3A; color: $text-color-base; background: linear-gradient(90deg, #381318, #171012); }
.container .content .goods .wrapper { padding: 0 22rpx; }
.container .content .goods .category .title { font-family: $font-heading; font-size: 30rpx; letter-spacing: 2rpx; }
.container .content .goods .category .items .good { align-items: flex-start; padding: 22rpx 0; border-bottom: 1rpx solid $border-color-light; }
.container .content .goods .wrapper .list .category .items .good .image { width: 176rpx; height: 202rpx; flex-shrink: 0; margin-right: 14rpx; border-radius: 6rpx; }
.container .content .goods .wrapper .list .category .items .good .right { height: auto; min-height: 202rpx; padding: 0; min-width: 0; }
.container .content .goods .category .items .good .right .name { white-space: normal; line-height: 1.5; font-size: 28rpx; }
.container .content .goods .wrapper .list .category .items .good .right .tips {
	display: -webkit-box;
	-webkit-box-orient: vertical;
	-webkit-line-clamp: 3;
	overflow: hidden;
	white-space: normal;
	overflow-wrap: anywhere;
	font-size: 24rpx;
	height: auto;
	line-height: 1.6;
}
.container .content .goods .category .items .good .right .price_and_action { flex-wrap: wrap; gap: 12rpx; margin-top: 10rpx; }
.container .cart-box { z-index: 100; height: auto; min-height: 108rpx; padding: 10rpx 10rpx 10rpx 20rpx; border: 1rpx solid $border-color-strong; border-radius: 14rpx; bottom: calc(16rpx + env(safe-area-inset-bottom)); }
/* #ifdef H5 */
.container .cart-box { bottom: calc(var(--window-bottom, 50px) + 12rpx); }
/* #endif */
.container .cart-box .mark { padding-left: 0; margin-right: 20rpx; }
.container .cart-box .cart-img { width: 60rpx; height: 60rpx; margin: 0; }
.container .cart-box .mark .tag { top: -14rpx; right: -10rpx; width: 34rpx; height: 34rpx; font-size: 20rpx; }
.container .cart-box .price { font-size: 32rpx; font-variant-numeric: tabular-nums; }
.cart-caption { display: block; font-size: 20rpx; color: $text-color-assist; margin-bottom: 5rpx; }
.container .cart-box .pay-btn { min-height: 44px; height: 84rpx; border-radius: 8rpx; font-size: 26rpx; }
.container .cart-popup .cart-list .wrapper .item .center { margin-right: 20rpx; }
.container .cart-popup .cart-list .wrapper .item .right { flex-shrink: 0; gap: 6px; }
.container .cart-popup .cart-list .wrapper .item .right .btn { display: flex; align-items: center; justify-content: center; width: 22px; height: 22px; min-width: 22px; min-height: 22px; margin: 0; padding: 0; border-radius: 50%; font-family: Arial, sans-serif; font-size: 16px; line-height: 1; }
.container .cart-popup .cart-list .wrapper .item .right .number { display: flex; align-items: center; justify-content: center; width: 24px; height: 22px; font-size: 14px; line-height: 1; }
.quantity-symbol { position: relative; flex-shrink: 0; width: 10px; height: 10px; }
.quantity-symbol__line { position: absolute; top: 50%; left: 50%; width: 10px; height: 2px; border-radius: 1px; background: currentColor; transform: translate(-50%, -50%); }
.quantity-symbol__line--vertical { width: 2px; height: 10px; }
.container .good-detail-modal .detail .wrapper .basic .name { font-family: $font-heading; }
.container .good-detail-modal .value { min-height: 44px; display: flex; align-items: center; }
.menu-empty { padding: 80rpx 12rpx; text-align: center; color: $text-color-assist; font-size: 25rpx; line-height: 1.9; }
.loading { flex-direction: column; gap: 28rpx; padding: 80rpx 32rpx; min-height: 65vh; }
.loading .scan-emblem { width: 140rpx; height: 140rpx; margin: 0; }
.scan-table-tip { font-size: 40rpx; }
.scan-caption { text-align: center; color: $text-color-assist; font-size: 25rpx; line-height: 1.9; }
@media (min-width: 768px) { .container .content .menus { width: 190px; } .container .content .goods .wrapper .list .category .items .good .image { width: 124px; height: 124px; } .container .content .goods .wrapper .list .category .items .good .right { min-height: 124px; } }

.container .content .menus .wrapper .menu.current { color: #F49AA2; box-shadow: none; border-radius: 4rpx; }
.container .content .goods .wrapper .list .category .items .good .right .price { color: $text-color-base; font-size: 30rpx; }
.container .content .goods .wrapper .list .category .items .good .right .btn-group .btn.property_btn { width: 44px; height: 44px; min-width: 44px; min-height: 44px; border: 0; background: radial-gradient(circle, $color-burgundy 0, $color-burgundy 12px, transparent 13px); font-size: 24px; }
.container .content .goods .wrapper .list .category .items .good .right .name { font-size: 28rpx; font-weight: 500; }
.container .content .goods .wrapper .list .category .items .good .right .tips { font-size: 24rpx; }
.container .content .goods .wrapper .list .category .items .good .right .btn-group .dot { top: 0; right: 0; color: $text-color-base; background: $color-burgundy; border: 0; font-size: 22rpx; }
.container .content .goods .category .title { font-family: $font-body; font-size: 26rpx; letter-spacing: 0; }
.container .nav .header .right { flex-shrink: 0; }
.menu-brand { min-width: 0; }
.menu-table { flex-wrap: wrap; font-size: 24rpx; }
.menu-search { border-color: $border-color-light; border-radius: 4rpx; }
.loading { position: relative; overflow: hidden; background: $bg-page; }
.loading .loading-background { position: absolute; top: 0; left: 0; width: 100%; height: 100%; margin: 0; }
.loading-shade { position: absolute; top: 0; left: 0; width: 100%; height: 100%; background: rgba(8,8,8,.58); }
.loading-content { position: relative; display: flex; flex-direction: column; align-items: center; gap: 28rpx; }
.loading .scan-caption { color: #E1D7CD; }
</style>

<style scoped>
.pending-order { margin: 12rpx 0; color: #f2c884; font-size: 24rpx; }
.category-image-placeholder { background: #30251e; }
.image-placeholder { display: flex; align-items: center; justify-content: center; background: #30251e; color: #b8aea1; font-size: 20rpx; }
.detail-original { position: absolute; inset: 0; opacity: 0; }
.detail-original--loaded { opacity: 1; }
.flavor-intro { white-space: pre-wrap; overflow-wrap: break-word; }
.detail-image-error { position: absolute; bottom: 16rpx; left: 0; right: 0; text-align: center; color: white; background: rgba(0,0,0,.7); font-size: 24rpx; padding: 12rpx; }
</style>
