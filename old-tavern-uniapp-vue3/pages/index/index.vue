<template>
  <layout>
    <view class="bar-home">
      <view class="hero">
        <swiper v-if="listAds.length" class="hero__swiper" circular autoplay indicator-dots>
          <swiper-item v-for="ad in listAds" :key="ad.id"><image class="hero__image" :src="resolveImageUrl(ad.image)" mode="aspectFill" /></swiper-item>
        </swiper>
        <image v-else class="hero__image" :src="fallbackHero" mode="aspectFill" />
        <view class="hero__mask" />
        <view class="hero__topline"><text>旧约酒馆</text><text class="hero__night">今夜 · 赴约</text></view>
        <view class="hero__brand">
          <image class="hero__logo" src="/static/tavern/brand.jpg" mode="aspectFit" />
          <text class="hero__slogan">以酒为约，今夜相逢。</text>
          <text class="hero__welcome">W E L C O M E</text>
        </view>
      </view>
      <view class="bar-home__content">
        <view class="section-caption"><text>推门入夜</text><text>THE OLD TAVERN</text></view>
        <view class="entry-card">
          <button class="entry-card__item entry-card__item--order" @tap="takein">
            <image class="card-background" src="/static/tavern/moon-frame.jpg" mode="aspectFill" />
            <view class="card-shade" />
            <image class="entry-card__icon" src="/static/tavern/goblet.png" />
            <text class="entry-card__title">{{ main.tableInfo?.tableId ? '继续点单' : '扫码点单' }}</text>
            <text class="entry-card__english">ORDER</text>
            <text class="entry-card__subtitle">{{ main.tableInfo?.tableCode ? main.tableInfo.tableCode + ' 桌 · 查看酒单' : '从一杯喜欢的酒开始' }}</text>
          </button>
          <button class="entry-card__item entry-card__item--reserve" @tap="reservation">
            <image class="card-background" src="/static/tavern/moon-roses.jpg" mode="aspectFill" />
            <view class="card-shade" />
            <image class="entry-card__icon" src="/static/tavern/candle.png" />
            <text class="entry-card__title">预约订座</text><text class="entry-card__english">RESERVATION</text>
            <text class="entry-card__subtitle">为下一次相逢留座</text>
          </button>
        </view>
        <view class="welcome">
          <image class="welcome__avatar" :src="avatarUrl" mode="aspectFill" @tap="login" />
          <view class="welcome__copy"><text class="welcome__title">{{ isLogin ? welcomeName + '，晚上好' : '欢迎赴约' }}</text><text class="welcome__desc">找个位置，慢慢喝一杯。</text></view>
          <button class="welcome__button" @tap="openMember">{{ isLogin ? '我的酒馆' : '会员登录' }} ›</button>
        </view>
        <button class="feature feature--coupons" @tap="openCoupons"><image class="card-background" src="/static/tavern/rose-frame.jpg" mode="aspectFill" /><view class="card-shade" /><text class="feature__eyebrow">A LITTLE GIFT FOR TONIGHT</text><text class="feature__title">我的礼遇</text><text class="feature__caption">查看可用优惠券</text><text class="feature__arrow">↗</text></button>
        <button class="feature feature--member" @tap="openMember"><image class="card-background" src="/static/tavern/interior.jpg" mode="aspectFill" /><view class="card-shade" /><text class="feature__eyebrow">THE TAVERN SOCIETY</text><text class="feature__title">赴约之人</text><text class="feature__caption">会员权益 · 我的酒馆</text><text class="feature__arrow">↗</text></button>
        <view class="home-story"><image class="home-story__seal" src="/static/tavern/brand-frame.jpg" mode="aspectFit" /><view><text class="home-story__title">夜色深处，自有归处。</text><text class="home-story__caption">一盏烛光，一杯酒，一段未完的故事。</text></view></view>
      </view>
      <view class="home-footer"><view class="home-footer__line" /><image class="tavern-icon" src="/static/tavern/rose.png" /><view class="home-footer__line" /></view>
      <text class="home-note">理性饮酒 · 未成年人请勿饮酒</text>
    </view>
  </layout>
</template>
<script setup>
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { menuAds } from '@/api/market'
import { storeToRefs } from 'pinia'
import { useMainStore } from '@/store/store'
import { resolveImageUrl } from '@/utils/image'

const main = useMainStore()
const { store, isLogin } = storeToRefs(main)
const listAds = ref([])
const fallbackHero = '/static/tavern/interior.jpg'
// 头像：微信登录返回的 member.avatar，未登录或无头像时用默认头像
const defaultAvatar = '/static/images/mine/default.png'
const avatarUrl = computed(() => (isLogin.value && main.member.avatar) ? main.member.avatar : defaultAvatar)
const welcomeName = computed(() => (isLogin.value && main.member.nickname) ? main.member.nickname : '请登录')

const handGetListAds = async () => {
  const shopId = main.tableInfo?.shopId || store.value.id || 0
  const data = await menuAds({ shop_id: shopId })
  if (!data) return
  listAds.value = data.list || []
  uni.setStorage({ key: 'isActive', data: data.isActive })
  if (listAds.value.length) uni.setStorage({ key: 'shopAd', data: listAds.value[0].image })
}

const login = () => {
  if (isLogin.value) return
  uni.navigateTo({ url: '/pages-user/login/login' })
}

const takein = () => {
  // 已绑定桌台（含冷启动后从 storage 恢复）直接进入点单页，不重复扫码
  if (main.tableInfo && main.tableInfo.tableId) {
    uni.switchTab({ url: '/pages/menu/menu' })
    return
  }
  uni.scanCode({
    onlyFromCamera: true,
    success: ({ result, path }) => {
      const qrCode = path || result
      if (!qrCode) return uni.showToast({ title: '未识别到桌码，请重新扫描', icon: 'none' })
      uni.setStorageSync('pendingTableQrCode', qrCode)
      uni.switchTab({ url: '/pages/menu/menu' })
    },
    fail: ({ errMsg = '' }) => {
      if (!/cancel/i.test(errMsg)) uni.showToast({ title: '扫码失败，请检查相机权限后重试', icon: 'none' })
    },
  })
}

const openMember = () => {
  if (!isLogin.value) return login()
  uni.switchTab({ url: '/pages/mine/mine' })
}
const openCoupons = () => {
  if (!isLogin.value) return login()
  uni.navigateTo({ url: '/pages-user/coupons/coupons' })
}

const reservation = () => {
  if (!isLogin.value) {
    uni.navigateTo({ url: '/pages-user/login/login' })
    return
  }
  uni.navigateTo({ url: '/pages-checkout/reservation/index' })
}

onShow(handGetListAds)
</script>

<style lang="scss">
page { background: $bg-page; }
.bar-home { background: $bg-page; color: $text-color-base; padding-bottom: 32rpx; }
.hero { position: relative; height: 890rpx; min-height: 420px; max-height: 650px; overflow: hidden; background: #000;
  &__swiper, &__image, &__mask { position: absolute; inset: 0; width: 100%; height: 100%; }
  &__image { height: 82%; }
  &__mask { background: linear-gradient(180deg, rgba(0,0,0,.08), rgba(0,0,0,.06) 30%, #000 57%); }
  &__topline { position: absolute; top: calc(var(--status-bar-height, 0px) + 36rpx); left: 36rpx; right: 36rpx; display: flex; justify-content: space-between; color: #EEE3D1; font-size: 24rpx; letter-spacing: 4rpx; }
  &__brand { position: absolute; bottom: 38rpx; left: 0; right: 0; display: flex; flex-direction: column; align-items: center; }
  &__logo { width: 430rpx; height: 242rpx; }
  &__slogan { margin-top: 18rpx; font-family: $font-heading; font-size: 28rpx; letter-spacing: 6rpx; }
  &__welcome { margin-top: 34rpx; padding: 12rpx 32rpx; border: 1rpx solid $border-color-strong; font-size: 22rpx; color: #D5C4AE; }
}
.bar-home__content { max-width: 900px; margin: auto; padding: 0 36rpx; }
/* #ifdef MP-WEIXIN */
.hero__night { display: none; }
/* #endif */
.section-caption { display: flex; align-items: center; justify-content: space-between; padding: 0 0 24rpx; color: $text-color-assist; font-size: 22rpx; letter-spacing: 3rpx; }
.card-background, .card-shade { position: absolute; inset: 0; width: 100%; height: 100%; pointer-events: none; }
.entry-card { display: grid; grid-template-columns: 1fr 1fr; gap: 20rpx;
  &__item { position: relative; overflow: hidden; display: flex; flex-direction: column; align-items: center; justify-content: center; margin: 0; padding: 32rpx 12rpx; min-height: 270rpx; color: $text-color-base; border: 1rpx solid #552027; border-radius: 4rpx; line-height: 1.5; }
  &__item .card-background { object-position: center 35%; }
  &__item .card-shade { background: linear-gradient(130deg, rgba(50,0,5,.48), rgba(8,8,8,.85)); }
  &__item > text, &__icon { position: relative; }
  &__item::after { border: 0; }
  &__icon { width: 72rpx; height: 72rpx; margin-bottom: 18rpx; }
  &__title { font-family: $font-heading; font-size: 34rpx; letter-spacing: 5rpx; }
  &__english { margin-top: 6rpx; color: #D7C4B8; font-size: 20rpx; letter-spacing: 2rpx; }
  &__subtitle { margin-top: 18rpx; color: #C9B8B0; font-size: 24rpx; }
}
.welcome { display: flex; align-items: center; gap: 18rpx; margin: 30rpx 0 48rpx; padding: 24rpx 0; border-bottom: 1rpx solid $border-color-light;
  &__avatar { width: 68rpx; height: 68rpx; border-radius: 50%; flex-shrink: 0; }
  &__copy { flex: 1; min-width: 0; }
  &__title { display: block; font-size: 26rpx; overflow-wrap: anywhere; }
  &__desc { display: block; margin-top: 8rpx; font-size: 24rpx; color: $text-color-assist; }
  &__button { flex-shrink: 0; min-height: 44px; margin: 0; padding: 0 8rpx; display: flex; align-items: center; font-size: 24rpx; color: #D8B6B8; background: transparent; }
  &__button::after { border: 0; }
}
.feature { position: relative; overflow: hidden; display: flex; flex-direction: column; align-items: flex-start; justify-content: center; width: 92%; min-height: 230rpx; padding: 30rpx; margin: 0 0 40rpx; line-height: 1.6; text-align: left; color: $text-color-base; border: 1rpx solid #552027; border-radius: 2rpx;
  > text { position: relative; }
  &::after { border: 0; }
  &--coupons .card-background { object-position: center 38%; }
  &--coupons .card-shade { background: linear-gradient(90deg, rgba(20,2,5,.5), rgba(8,8,8,.72)); }
  &--member { margin-left: auto; }
  &--member .card-background { object-position: center 52%; }
  &--member .card-shade { background: linear-gradient(90deg, rgba(30,3,8,.78), rgba(8,8,8,.65)); }
  &__eyebrow { font-size: 20rpx; letter-spacing: 2rpx; color: #CEB3AA; }
  &__title { margin: 12rpx 0; font-family: $font-heading; font-size: 40rpx; letter-spacing: 6rpx; }
  &__caption { font-size: 24rpx; color: #DBCCC1; }
  .feature__arrow { position: absolute; right: 28rpx; top: 22rpx; font-size: 36rpx; }
}
.home-story { display: flex; align-items: center; gap: 28rpx; padding: 28rpx 0; border-top: 1rpx solid $border-color-light;
  &__seal { width: 150rpx; height: 160rpx; flex-shrink: 0; }
  &__title { display: block; font-family: $font-heading; font-size: 30rpx; line-height: 1.7; }
  &__caption { display: block; margin-top: 16rpx; color: $text-color-assist; font-size: 24rpx; line-height: 1.8; }
}
.home-footer { display: flex; align-items: center; justify-content: center; gap: 24rpx; margin: 32rpx 0 20rpx; }
.home-footer__line { width: 90rpx; height: 1rpx; background: $border-color; }
.home-note { display: block; text-align: center; color: $text-color-assist; font-size: 22rpx; letter-spacing: 2rpx; }
</style>
