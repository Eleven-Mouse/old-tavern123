<template>
  <layout>
    <uv-navbar :fixed="false" title="选择酒品" left-arrow @leftClick="$onClickLeft" />
    <view class="menu-page">
      <view v-if="loading" class="loading"><uv-loading-icon color="#D4AF7A" size="40" mode="circle" /></view>
      <view v-else>
        <view v-for="category in goods" :key="category.id" class="category">
          <text class="category__title">{{ category.name }}</text>
          <view v-for="item in category.goodsList" :key="item.id" class="product" @tap="openProduct(category, item)">
            <image :src="item.image" mode="aspectFill" class="product__image" />
            <view class="product__info"><text>{{ item.storeName }}</text><text class="product__detail">{{ item.storeInfo }}</text><text class="product__price">￥{{ item.price }}</text></view>
            <text class="product__count" v-if="countFor(item.id)">{{ countFor(item.id) }}</text>
          </view>
        </view>
        <view class="empty" v-if="!goods.length">暂无可预订酒品</view>
      </view>
      <view class="bottom"><text>已选 {{ itemCount }} 件，合计 ￥{{ total }}</text><button @tap="finish">选好了，返回预约</button></view>
    </view>

    <uv-popup ref="popup" mode="bottom" round="16">
      <view class="popup" v-if="current">
        <text class="popup__name">{{ current.storeName }}</text>
        <view v-for="(attr, attrIndex) in current.productAttr || []" :key="attrIndex" class="attr"><text>{{ attr.attrName }}</text><view><text v-for="value in attr.attrValueArr" :key="value" class="option" :class="{ active: values[attrIndex] === value }" @tap="selectValue(attrIndex, value)">{{ value }}</text></view></view>
        <view class="quantity"><text @tap="changeQuantity(-1)">−</text><text>{{ quantity }}</text><text @tap="changeQuantity(1)">+</text></view>
        <button @tap="addCurrent">加入预约清单 ￥{{ currentPrice }}</button>
      </view>
    </uv-popup>
  </layout>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { menuGoods } from '@/api/goods'
import { getReservationDraft, saveReservationDraft } from '@/utils/reservation-draft'

const goods = ref([])
const cart = ref([])
const loading = ref(true)
const current = ref(null)
const category = ref(null)
const values = ref([])
const quantity = ref(1)
const popup = ref()
const shopId = ref('')
const itemCount = computed(() => cart.value.reduce((sum, item) => sum + item.number, 0))
const total = computed(() => cart.value.reduce((sum, item) => sum + item.number * Number(item.price), 0).toFixed(2))
const currentPrice = computed(() => getSku().price)

onLoad(async (options) => {
  shopId.value = options.shopId || ''
  cart.value = getReservationDraft()
  if (!shopId.value) {
    uni.showToast({ title: '未获取到预约门店', icon: 'none' })
    setTimeout(() => uni.navigateBack(), 600)
    return
  }
  try {
    const data = await menuGoods({ shopId: shopId.value })
    goods.value = Array.isArray(data) ? data : (data?.list || [])
  } catch (error) {
    uni.showToast({ title: '酒品加载失败，请稍后重试', icon: 'none' })
  } finally {
    loading.value = false
  }
})

const countFor = id => cart.value.filter(item => item.id === id).reduce((sum, item) => sum + item.number, 0)
const openProduct = (selectedCategory, item) => {
  category.value = selectedCategory
  current.value = JSON.parse(JSON.stringify(item))
  values.value = (current.value.productAttr || []).map(attr => attr.attrValueArr[0])
  quantity.value = 1
  popup.value.open()
}
const getSku = () => {
  const fallback = { price: current.value?.price || '0.00', image: current.value?.image || '', valueStr: values.value.join(',') }
  if (!current.value?.productValue || !values.value.length) return fallback
  const rawKey = values.value.join(',')
  const sortedKey = [...values.value].sort((a, b) => a.localeCompare(b)).join(',')
  const sku = current.value.productValue[rawKey] || current.value.productValue[sortedKey]
  return sku ? { ...fallback, ...sku, valueStr: rawKey } : fallback
}
const selectValue = (index, value) => { values.value[index] = value }
const changeQuantity = delta => { quantity.value = Math.max(1, quantity.value + delta) }
const addCurrent = () => {
  const sku = getSku()
  const item = { id: current.value.id, cate_id: category.value.id, name: current.value.storeName, price: Number(sku.price).toFixed(2), number: quantity.value, image: sku.image || current.value.image, valueStr: sku.valueStr, itemRemark: '' }
  const index = cart.value.findIndex(saved => saved.id === item.id && saved.valueStr === item.valueStr)
  if (index >= 0) cart.value[index].number += item.number
  else cart.value.push(item)
  saveReservationDraft(cart.value)
  popup.value.close()
}
const finish = () => {
  saveReservationDraft(cart.value)
  uni.navigateBack()
}
</script>

<style lang="scss" scoped>
.menu-page { min-height: 100vh; padding: 24rpx 24rpx 140rpx; color: $text-color-base; background: $bg-page; box-sizing: border-box; }.loading, .empty { display: flex; justify-content: center; padding: 80rpx 0; }.category { margin-bottom: 28rpx; }.category__title { display: block; margin-bottom: 16rpx; font-size: 30rpx; font-weight: 600; }.product { display: flex; align-items: center; position: relative; margin-bottom: 16rpx; padding: 18rpx; border-radius: 14rpx; background: $bg-color; }.product__image { width: 112rpx; height: 112rpx; border-radius: 10rpx; }.product__info { display: flex; flex: 1; flex-direction: column; margin-left: 18rpx; font-size: 28rpx; }.product__detail { margin-top: 8rpx; color: $text-color-assist; font-size: 22rpx; }.product__price { margin-top: 10rpx; color: $color-primary; }.product__count { color: $color-primary; font-size: 28rpx; }.bottom { position: fixed; right: 0; bottom: 0; left: 0; display: flex; align-items: center; justify-content: space-between; padding: 18rpx 24rpx; background: $bg-color; box-shadow: 0 -2rpx 12rpx rgba(0, 0, 0, .08); }.bottom button, .popup button { margin: 0; color: $color-on-primary; background: $color-primary; font-size: 26rpx; }.popup { padding: 32rpx; }.popup__name { display: block; margin-bottom: 28rpx; font-size: 32rpx; font-weight: 600; }.attr { margin-bottom: 24rpx; }.attr > text { display: block; margin-bottom: 12rpx; }.option { display: inline-block; margin: 0 14rpx 12rpx 0; padding: 12rpx 20rpx; border: 1rpx solid $border-color; border-radius: 8rpx; }.option.active { border-color: $color-primary; color: $color-primary; }.quantity { display: flex; gap: 32rpx; align-items: center; justify-content: center; margin: 30rpx 0; font-size: 34rpx; }
</style>
