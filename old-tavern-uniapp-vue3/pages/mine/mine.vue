<template>
	<layout>
		<view class="mine-page">
			<view class="mine-backdrop"><image src="/static/tavern/interior.jpg" mode="aspectFill" /><view class="mine-backdrop__shade" /></view>
			<uv-navbar :fixed="false" :title="title" left-icon="" bg-color="transparent" />
			<view class="mine-content">
				<view class="mine-profile">
					<button class="mine-profile__identity" @tap="isLogin ? serv({type:'pages',pages:'/pages-user/mine/userinfo'}) : login()">
						<image class="mine-profile__avatar" :src="isLogin && member.avatar ? resolveImageUrl(member.avatar) : '/static/images/mine/default.png'" mode="aspectFill" />
						<view class="mine-profile__copy"><text class="mine-profile__name">{{ isLogin ? member.nickname || '赴约的朋友' : '欢迎赴约' }}</text><text class="mine-profile__caption">{{ isLogin ? '今夜，欢迎回到旧约。' : '登录后，查看你的专属礼遇' }}</text></view>
					</button>
					<button class="mine-profile__edit" @tap="isLogin ? serv({type:'pages',pages:'/pages-user/mine/userinfo'}) : login()">{{ isLogin ? '个人资料' : '去登录' }}<uv-icon name="arrow-right" color="#F4E9DB" size="17" :bold="true" /></button>
				</view>

				<view class="member-card">
					<view class="member-card__top"><text class="member-card__eyebrow">THE TAVERN SOCIETY</text><image class="member-card__crest" src="/static/tavern/crest.png" /></view>
					<view class="member-card__heading"><text class="member-card__level">{{ isLogin ? benefitSummary?.levelName || '我的会员礼遇' : '相逢旧约，礼遇今夜' }}</text><button class="member-card__link" @tap="openBenefits">礼遇详情<uv-icon name="arrow-right" color="#F3D6A5" size="17" :bold="true" /></button></view>
					<text class="member-card__caption">{{ isLogin ? '会员编号：' + (benefitSummary?.memberCode || member.memberCode || '暂未生成') : '一杯酒的相逢，也值得被珍藏。' }}</text>
					<view class="member-card__stats">
						<button class="member-card__stat" @tap="openPoints"><text class="member-card__value">{{ isLogin ? operationInfo?.points ?? '—' : '—' }}<text v-if="isLogin && operationInfo?.points != null" class="member-card__unit">分</text></text><view class="member-card__label"><text>兑礼积分</text><uv-icon name="arrow-right" color="#F3D6A5" size="15" :bold="true" /></view></button>
						<button class="member-card__stat" @tap="openPromotionBenefits"><text class="member-card__value"><text v-if="isLogin && benefitSummary" class="member-card__unit">¥</text>{{ isLogin && benefitSummary ? benefitSummary.giftRemain || 0 : '—' }}</text><view class="member-card__label"><text>促销权益</text><uv-icon name="arrow-right" color="#F3D6A5" size="15" :bold="true" /></view></button>
					</view>
					<button v-if="isLogin && ((benefitSummary?.expiringGifts || []).length || couponReminders.length)" class="member-card__notice" @tap="openBenefits"><uv-icon name="clock" color="#E8BC92" size="14" /><text>{{ (benefitSummary?.expiringGifts || []).length + couponReminders.length }} 项礼遇将在 7 天内到期，查看详情</text><uv-icon name="arrow-right" color="#E8BC92" size="10" /></button>
				</view>

				<view class="mine-section mine-shortcuts">
					<view class="mine-section__heading"><text class="mine-section__title">常用服务</text><text class="mine-section__caption">每一次相逢，都在这里</text></view>
					<view class="mine-shortcuts__grid">
						<button class="mine-shortcut" @tap="serv({type:'pages',pages:'/pages/order/order'})"><view class="mine-shortcut__icon"><uv-icon name="order" color="#D96671" size="25" /></view><text>我的订单</text></button>
						<button class="mine-shortcut" @tap="serv({type:'pages',pages:'/pages-user/coupons/coupons'})"><view class="mine-shortcut__icon"><uv-icon name="coupon" color="#D96671" size="25" /></view><text>优惠券</text></button>
						<button class="mine-shortcut" @tap="serv({type:'pages',pages:'/pages-user/mine/bottles'})"><view class="mine-shortcut__icon"><view class="mine-shortcut__bottle" /></view><text>我的存酒</text></button>
						<button class="mine-shortcut" @tap="serv({type:'pages',pages:'/pages-user/mine/lottery'})"><view class="mine-shortcut__icon"><uv-icon name="list" color="#D96671" size="25" /></view><text>抽奖记录</text></button>
					</view>
				</view>

				<view v-if="isLogin" class="mine-section mine-details">
					<button class="mine-details__toggle" @tap="openExpiryBenefits"><view><text class="mine-section__title">权益与到期提醒</text><text class="mine-details__caption">查看权益金额、积分与到期时间</text></view><uv-icon name="arrow-right" color="#F4E9DB" size="18" :bold="true" /></button>
				</view>
				<view class="mine-footer"><image src="/static/tavern/rose.png" /><text>以酒为约，今夜相逢。</text></view>
			</view>
		</view>
		<uv-popup ref="expiryPopup" mode="center" bg-color="#121010" round="16rpx" closeable :safe-area-inset-bottom="false">
			<view class="expiry-popup">
				<text class="expiry-popup__title">权益与到期提醒</text>
				<view v-if="expiryLoading" class="mine-empty">正在加载权益…</view>
				<view v-else-if="expiryError" class="mine-empty"><text>{{ expiryError }}</text><button class="mine-secondary-button" @tap="openExpiryBenefits">重新加载</button></view>
				<template v-else-if="expiryOverview">
					<text class="mine-description">仅展示尚未过期的权益，最近到期的排在最上面。</text>
					<scroll-view scroll-y class="expiry-popup__list">
						<view v-for="item in expiryOverview.items" :key="item.key" class="expiry-popup__item">
							<text>{{ item.name }}</text>
							<text class="expiry-popup__value">{{ item.value }} {{ item.unit }}</text>
							<text class="mine-description">{{ formatMemberTime(item.expireTime) }} 到期</text>
						</view>
						<view v-if="!expiryOverview.items.length" class="mine-empty">暂无有到期时间的可用权益</view>
					</scroll-view>
					<view class="expiry-popup__points"><text>可用兑礼积分：{{ expiryOverview.points }} 分</text><text v-if="expiryOverview.pendingPoints > 0" class="mine-description">另有 {{ expiryOverview.pendingPoints }} 分待管理员补设期限，暂不可兑换</text></view>
				</template>
			</view>
		</uv-popup>
		<uv-popup ref="promotionPopup" mode="center" bg-color="#121010" round="16rpx" closeable :safe-area-inset-bottom="false">
			<view class="promotion-popup">
				<text class="promotion-popup__title">促销权益</text>
				<text v-if="promotionLoading">正在加载会员权益…</text>
				<template v-else-if="promotionInfo">
					<text>会员折扣：{{ Number(promotionInfo.discount) * 10 }} 折</text>
					<text>资格期限：{{ promotionInfo.expireTime ? formatMemberTime(promotionInfo.expireTime) : '长期有效／普通会员' }}</text>
				</template>
				<template v-else>
					<text>权益读取失败，请重试</text>
					<button class="mine-secondary-button" @tap="openPromotionBenefits">重新加载</button>
				</template>
			</view>
		</uv-popup>
	</layout>
</template>

<script setup>
import {
  ref,
  computed,
  watch
} from 'vue'
import { useMainStore } from '@/store/store'
import { storeToRefs } from 'pinia'
import pagesConfig from '@/pages.json'
import { onShow} from '@dcloudio/uni-app'
import { formatDateTime,kmUnit } from '@/utils/util'
import {
  userGetUserInfo,
  memberBenefitSummary,
  memberCouponExpiryReminders,
  memberExpiryOverview,
  memberOperation
} from '@/api/user'
import { resolveImageUrl } from '@/utils/image'
const main = useMainStore()
const { member,isLogin } = storeToRefs(main)

const title = ref('我的酒馆')
const formatMemberTime = value => formatDateTime(new Date(value))
const openBenefits = () => serv({ type: 'pages', pages: '/pages-user/mine/benefits' })
const openPoints = () => serv({ type: 'pages', pages: '/pages-user/mine/points' })
const benefitSummary = ref(null)
const operationInfo = ref(null)
const expiryPopup = ref(null)
const expiryOverview = ref(null)
const expiryLoading = ref(false)
const expiryError = ref('')
let expiryRequest = 0
const clearExpiry = () => {
	expiryRequest++
	expiryOverview.value = null
	expiryLoading.value = false
	expiryError.value = ''
	expiryPopup.value?.close()
}
watch([() => member.value.id, isLogin], clearExpiry)
const openExpiryBenefits = async () => {
	if (!isLogin.value) return login()
	if (expiryLoading.value) return
	expiryPopup.value.open()
	const request = ++expiryRequest
	const identity = member.value.id
	expiryLoading.value = true
	expiryOverview.value = null
	expiryError.value = ''
	try {
		const data = await memberExpiryOverview()
		if (request === expiryRequest && isLogin.value && member.value.id === identity) expiryOverview.value = data
	} catch {
		if (request === expiryRequest && isLogin.value && member.value.id === identity) expiryError.value = '权益读取失败，请重试'
	} finally {
		if (request === expiryRequest) expiryLoading.value = false
	}
}
const promotionPopup = ref(null)
const promotionInfo = ref(null)
const promotionLoading = ref(false)
const openPromotionBenefits = async () => {
	if (!isLogin.value) return login()
	if (promotionLoading.value) return
	promotionPopup.value.open()
	promotionInfo.value = null
	promotionLoading.value = true
	const identity = member.value.id
	try {
		const info = await memberOperation()
		if (isLogin.value && member.value.id === identity) promotionInfo.value = info
	} catch {
		// 保留失败提示，允许用户主动重试。
	} finally {
		promotionLoading.value = false
	}
}
watch(() => member.value.id, () => { promotionInfo.value = null; promotionPopup.value?.close() })
const couponReminders = ref([])
watch(() => member.value.id, () => { operationInfo.value = null })
const growthValue = computed(() => { 
	if (!isLogin.value) return 0
	const {
		currentValue,
		needValue
	} = member.value
	return currentValue / (currentValue + needValue) * 100
})

onShow(() => {
	getUserInfo();
})


const getUserInfo = async() => {
	if (isLogin.value) {
		const [data, summary] = await Promise.all([userGetUserInfo(), memberBenefitSummary()]);
		if (data) main.SET_MEMBER(data);
		benefitSummary.value = summary || null
		const identity = member.value.id
		try { const info = await memberOperation(); if (isLogin.value && member.value.id === identity) operationInfo.value = info } catch { operationInfo.value = null }
		const coupons = await memberCouponExpiryReminders()
		couponReminders.value = coupons || []
	} else {
		couponReminders.value = []
		operationInfo.value = null
	}
}
const login = () => {
	uni.navigateTo({
		url: '/pages-user/login/login'
	})
}
const packages = () => {
	if (!isLogin.value) {
		login()
		return
	}
	uni.navigateTo({
		url: '/pages-checkout/packages/index'
	})
}
const serv = (item) => {
	switch (item.type) {
		case 'pages':
			if (!isLogin.value) {
				login()
				return
			}
			const route = (item.pages || '').split('?')[0].replace(/^\//, '')
			const registered = pagesConfig.pages.some(page => page.path === route)
				|| pagesConfig.subPackages.some(group => group.pages.some(page => `${group.root}/${page.path}` === route))
			if (!registered) {
				uni.showToast({ title: '该服务暂未开放', icon: 'none' })
				return
			}
			if (pagesConfig.tabBar.list.some(page => page.pagePath === route)) {
				uni.switchTab({ url: '/' + route })
			} else {
				uni.navigateTo({ url: item.pages })
			}
			break;
		case 'miniprogram':
			uni.navigateToMiniProgram({
				appId: item.app_id
			})
			break;
		case 'menu':
			uni.showToast({ title: '该服务暂未开放', icon: 'none' })
			break;
		case 'content':
			uni.navigateTo({
				url: '/pages-user/mine/content?id=' + item.id + '&name=' + item.name
			})
			break;
	}
}



</script>

<style lang="scss" scoped>
.mine-page { position: relative; min-height: 100vh; background: $bg-page; color: $text-color-base; }
.mine-backdrop { position: absolute; top: 0; left: 0; right: 0; height: 410rpx; overflow: hidden; pointer-events: none;
	image, &__shade { position: absolute; width: 100%; height: 100%; }
	&__shade { background: linear-gradient(180deg, rgba(8,8,8,.56), rgba(8,8,8,.82) 55%, $bg-page); }
}
:deep(.uv-navbar__content__title) { color: $text-color-base; font-size: 30rpx; font-weight: 500; }
.mine-content { position: relative; max-width: 900px; margin: auto; padding: 0 32rpx 24rpx; }
button { margin: 0; padding: 0; color: inherit; background: transparent; border-radius: 0; line-height: 1.5; font-size: 26rpx;
	&::after { border: 0; }
	&[disabled] { opacity: .45; }
}
.mine-profile { display: flex; align-items: center; gap: 18rpx; padding: 36rpx 0 32rpx;
	&__identity { display: flex; align-items: center; gap: 22rpx; min-width: 0; flex: 1; text-align: left; }
	&__avatar { flex-shrink: 0; width: 104rpx; height: 104rpx; border-radius: 50%; border: 2rpx solid rgba(230,210,192,.35); background: $bg-color-grey; }
	&__copy { flex: 1; min-width: 0; }
	&__name { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 36rpx; font-weight: 600; }
	&__caption { display: block; margin-top: 10rpx; color: #C7BEB4; font-size: 24rpx; line-height: 1.6; }
	&__edit { display: flex; align-items: center; justify-content: flex-end; gap: 8rpx; flex-shrink: 0; min-height: 44px; font-size: 24rpx; color: #D4C6BB; }
}
.member-card { position: relative; overflow: hidden; padding: 26rpx 28rpx 0; margin-bottom: 28rpx; border: 1rpx solid #71363D; border-radius: 16rpx; background: radial-gradient(ellipse at 100% 0, #64242C, transparent 70%), linear-gradient(120deg, #291315, #1B1113);
	&__top, &__heading { display: flex; align-items: center; justify-content: space-between; gap: 16rpx; }
	&__eyebrow { font-size: 20rpx; color: #D4B4A4; letter-spacing: 3rpx; }
	&__crest { width: 42rpx; height: 42rpx; opacity: .8; }
	&__heading { margin-top: 12rpx; align-items: flex-start; }
	&__level { flex: 1; min-width: 0; font-family: $font-heading; font-size: 40rpx; line-height: 1.5; overflow-wrap: anywhere; }
	&__link { display: flex; align-items: center; gap: 6rpx; flex-shrink: 0; min-height: 44px; margin-top: -8rpx; font-size: 24rpx; color: #E5C1B7; }
	&__caption { display: block; margin-top: 8rpx; font-size: 24rpx; color: #CDB5AA; }
	&__stats { display: grid; grid-template-columns: 1fr 1fr; margin-top: 28rpx; padding: 22rpx 0; border-top: 1rpx solid rgba(216,174,161,.2); }
	&__stat { display: flex; flex-direction: column; align-items: flex-start; gap: 10rpx; padding: 0 20rpx; min-height: 88rpx; text-align: left;
		&:first-child { padding-left: 0; border-right: 1rpx solid rgba(216,174,161,.2); }
	}
	&__value { font-size: 42rpx; font-weight: 600; font-variant-numeric: tabular-nums; line-height: 1.2; overflow-wrap: anywhere; }
	&__unit { font-size: 22rpx; font-weight: 400; margin: 0 6rpx; }
	&__label { display: flex; align-items: center; gap: 10rpx; color: #CEB6AE; font-size: 24rpx; }
	&__notice { display: flex; align-items: center; gap: 12rpx; width: calc(100% + 56rpx); margin: 0 -28rpx; padding: 18rpx 24rpx; min-height: 44px; text-align: left; color: #E8BC92; background: rgba(0,0,0,.2); font-size: 23rpx;
		text { flex: 1; }
	}
}
.mine-section { margin-bottom: 24rpx; padding: 26rpx; background: $bg-color; border: 1rpx solid $border-color-light; border-radius: 14rpx;
	&__heading { display: flex; align-items: center; justify-content: space-between; gap: 16rpx; margin-bottom: 24rpx; }
	&__title { display: block; font-size: 29rpx; font-weight: 500; }
	&__caption { font-size: 22rpx; color: #A9958D; }
}
.mine-shortcuts { padding-bottom: 20rpx;
	&__grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 4rpx; }
}
.mine-shortcut { display: flex; flex-direction: column; align-items: center; gap: 14rpx; min-height: 120rpx; font-size: 24rpx;
	&__icon { display: flex; align-items: center; justify-content: center; width: 72rpx; height: 72rpx; border-radius: 20rpx; background: #241719; }
	&__bottle { position: relative; box-sizing: border-box; width: 24rpx; height: 30rpx; margin-top: 10rpx; border: 3rpx solid #D96671; border-radius: 8rpx 8rpx 5rpx 5rpx;
		&::before { content: ''; position: absolute; box-sizing: border-box; width: 12rpx; height: 12rpx; left: 3rpx; top: -13rpx; border: 3rpx solid #D96671; border-bottom: 0; border-radius: 3rpx 3rpx 0 0; }
		&::after { content: ''; position: absolute; left: 2rpx; right: 2rpx; top: 11rpx; border-top: 2rpx solid #D96671; }
	}
}
.mine-details { padding: 0 26rpx;
	&__toggle { display: flex; align-items: center; justify-content: space-between; gap: 20rpx; width: 100%; min-height: 128rpx; text-align: left; }
	&__caption { display: block; margin-top: 10rpx; font-size: 24rpx; color: $text-color-assist; }
}
.mine-description { display: block; color: $text-color-assist; font-size: 24rpx; line-height: 1.8; }
.expiry-popup { box-sizing: border-box; width: 660rpx; max-width: 90vw; padding: 40rpx 28rpx 28rpx; color: $text-color-base; font-size: 26rpx;
	&__title { display: block; padding: 0 40rpx 24rpx 0; font-size: 30rpx; }
	&__list { height: 46vh; margin-top: 16rpx; }
	&__item { display: flex; flex-direction: column; gap: 10rpx; padding: 24rpx 0; border-bottom: 1rpx solid $border-color-light; overflow-wrap: anywhere; }
	&__value { color: #E8BC92; font-size: 30rpx; font-variant-numeric: tabular-nums; }
	&__points { padding-top: 24rpx; border-top: 1rpx solid $border-color-light; }
}
.promotion-popup { display: flex; flex-direction: column; gap: 14rpx; box-sizing: border-box; width: 640rpx; max-width: 90vw; padding: 36rpx 28rpx; color: $text-color-base; font-size: 25rpx; line-height: 1.8; overflow-wrap: anywhere;
	&__title { padding-bottom: 20rpx; margin-bottom: 10rpx; border-bottom: 1rpx solid $border-color-light; font-size: 29rpx; }
}
.mine-secondary-button { width: 100%; min-height: 44px; padding: 18rpx 20rpx; background: $bg-color-grey; color: $text-color-base; border-radius: 8rpx; font-size: 25rpx; }
.mine-text-button { display: flex; align-items: center; gap: 10rpx; min-height: 44px; font-size: 24rpx; color: $text-color-assist; }
.mine-records .mine-section__heading { margin-bottom: 12rpx; }
.mine-record { display: flex; flex-direction: column; gap: 10rpx; padding: 24rpx 0; font-size: 24rpx; color: $text-color-assist; line-height: 1.8; border-bottom: 1rpx solid $border-color-light; overflow-wrap: anywhere;
	&__heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 20rpx; color: $text-color-base; }
	&__amount { font-size: 30rpx; white-space: nowrap; }
}
.mine-empty { display: flex; flex-direction: column; align-items: center; gap: 20rpx; padding: 38rpx 0; font-size: 24rpx; color: $text-color-assist; }
.mine-footer { display: flex; flex-direction: column; align-items: center; gap: 16rpx; padding: 22rpx 0 30rpx; font-family: $font-heading; color: #A9958D; font-size: 23rpx; letter-spacing: 4rpx;
	image { width: 40rpx; height: 40rpx; opacity: .7; }
}
@media (max-width: 350px) { .mine-profile__name { font-size: 32rpx; } .mine-section__caption { display: none; } }
</style>
