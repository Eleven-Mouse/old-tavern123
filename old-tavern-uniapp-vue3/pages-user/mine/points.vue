<template>
  <layout>
    <view class="member-page">
      <uv-navbar :fixed="false" title="兑礼积分" left-arrow @leftClick="$onClickLeft" />
      <view v-if="isLogin" class="member-content">
        <view class="points-balance">
          <text class="mine-description">我的兑礼积分</text>
          <text class="points-balance__value">
            {{ operationInfo?.points ?? '—' }}
            <text class="points-balance__unit">分</text>
          </text>
          <text class="mine-description">仅到店兑换礼品，不可抵现</text>
        </view>
        <text v-if="loading || pointsLoading" class="mine-description">正在加载积分与礼品…</text>
        <view v-if="error" class="mine-detail-block">
          <text>{{ error }}</text>
          <button class="mine-secondary-button" @tap="loadDetails">重新加载</button>
        </view>
        <view class="member-panel">
          <view class="mine-detail-block">
            <text class="mine-detail-block__title">到店礼品</text>
            <text class="mine-description">请到店联系店长办理兑换，页面不提供线上兑换。</text>
            <text v-if="!loading && !pointsLoading && !pointGifts.length" class="mine-description">
              暂无到店礼品
            </text>
            <view class="gift-grid">
              <view v-for="gift in pointGifts" :key="gift.id" class="gift-card">
                <image
                  v-if="giftImages[giftImageKey(gift)] && !imageErrors[giftImageKey(gift)]"
                  class="gift-card__image"
                  :src="giftImages[giftImageKey(gift)]"
                  mode="aspectFill"
                  @error="imageErrors[giftImageKey(gift)] = true"
                />
                <view v-else class="gift-card__placeholder" @tap="retryGiftImage(gift)">
                  <uv-icon name="photo" color="#A9958D" size="32" />
                  <text>{{ imageErrors[giftImageKey(gift)] ? '图片加载失败，点击重试' : gift.image ? '图片加载中' : '暂无礼品图片' }}</text>
                </view>
                <view class="gift-card__info">
                  <text class="gift-card__name">{{ gift.title }}</text>
                  <text class="gift-card__points">
                    {{ gift.score }} 积分
                    <text class="gift-card__unit">／件</text>
                  </text>
                </view>
              </view>
            </view>
            <button
              v-if="pointGifts.length < giftTotal"
              class="mine-secondary-button"
              :disabled="pointsLoading"
              @tap="loadMoreGifts"
            >
              加载更多礼品
            </button>
          </view>
          <view class="mine-detail-block">
            <text class="mine-detail-block__title">我的兑换记录</text>
            <text v-if="!loading && !pointsLoading && !giftRecords.length" class="mine-description">
              暂无兑换记录
            </text>
            <text v-for="record in giftRecords" :key="record.id">
              {{ record.title }} ×{{ record.quantity }} · {{ record.totalPoints }} 积分 ·
              {{ ['待交付', '已交付', '已撤销', '已退礼'][record.status] }}
            </text>
            <button
              v-if="giftRecords.length < giftRecordTotal"
              class="mine-secondary-button"
              :disabled="pointsLoading"
              @tap="loadMoreGiftRecords"
            >
              加载更多兑换记录
            </button>
          </view>
          <view v-if="pointsError" class="mine-detail-block">
            <text>{{ pointsError }}</text>
            <button class="mine-secondary-button" :disabled="pointsLoading" @tap="loadGifts">
              重新加载
            </button>
          </view>
        </view>
      </view>
    </view>
  </layout>
</template>

<script setup>
import { ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { onShow } from '@dcloudio/uni-app'
import { useMainStore } from '@/store/store'
import { giftThumbnailUrl } from '@/utils/image'
import cookie from '@/utils/cookie'
import { memberOperation, offlineGiftCatalog, offlineGiftHistory } from '@/api/user'

const { member, isLogin } = storeToRefs(useMainStore())
const loading = ref(false)
const error = ref('')
const operationInfo = ref(null)
const pointsLoading = ref(false),
  pointsError = ref('')
const imageErrors = ref({})
const giftImages = ref({})
const loadingImages = new Set()
let imageGeneration = 0
const giftImageKey = gift => JSON.stringify([gift.id, gift.image || ''])
const loadGiftImage = gift => {
  if (!gift.image) return
  const key = giftImageKey(gift)
  if (giftImages.value[key] || loadingImages.has(key)) return
  const url = giftThumbnailUrl(gift.id, gift.image)
  if (!url) { imageErrors.value[key] = true; return }
  const generation = imageGeneration
  loadingImages.add(key)
  uni.downloadFile({ url, header: { Authorization: 'Bearer ' + cookie.get('accessToken') },
    success: result => {
      if (generation !== imageGeneration) return
      loadingImages.delete(key)
      if (result.statusCode === 200 && result.tempFilePath) giftImages.value[key] = result.tempFilePath
      else { imageErrors.value[key] = true; console.warn('礼品缩略图加载失败', gift.id, result.statusCode) }
    },
    fail: () => { if (generation === imageGeneration) { loadingImages.delete(key); imageErrors.value[key] = true; console.warn('礼品缩略图加载失败', gift.id) } }
  })
}
const retryGiftImage = gift => { delete imageErrors.value[giftImageKey(gift)]; delete giftImages.value[giftImageKey(gift)]; loadGiftImage(gift) }
const pointGifts = ref([]),
  giftTotal = ref(0),
  giftPage = ref(1)
const giftRecords = ref([]),
  giftRecordTotal = ref(0),
  giftRecordPage = ref(1)
const clearDetails = () => {
  operationInfo.value = null
  imageGeneration++
  loadingImages.clear()
  imageErrors.value = {}
  giftImages.value = {}
  pointGifts.value = []
  giftTotal.value = 0
  giftPage.value = 1
  giftRecords.value = []
  giftRecordTotal.value = 0
  giftRecordPage.value = 1
  pointsError.value = ''
}
watch(() => [member.value.id, isLogin.value], clearDetails)
const loadGifts = async () => {
  if (pointsLoading.value || !isLogin.value) return
  const id = member.value.id
  pointsLoading.value = true
  pointsError.value = ''
  try {
    const [gifts, records] = await Promise.all([
      offlineGiftCatalog({ pageNo: 1, pageSize: 10 }),
      offlineGiftHistory({ pageNo: 1, pageSize: 10 }),
    ])
    if (!isLogin.value || member.value.id !== id) return
    pointGifts.value = gifts.list
    gifts.list.forEach(loadGiftImage)
    giftTotal.value = gifts.total
    giftPage.value = 2
    giftRecords.value = records.list
    giftRecordTotal.value = records.total
    giftRecordPage.value = 2
  } catch {
    if (isLogin.value && member.value.id === id)
      pointsError.value = '礼品或兑换记录读取失败，请重试'
  } finally {
    pointsLoading.value = false
  }
}
const loadMoreGifts = async () => {
  if (pointsLoading.value || !isLogin.value) return
  const id = member.value.id
  pointsLoading.value = true
  pointsError.value = ''
  try {
    const data = await offlineGiftCatalog({ pageNo: giftPage.value, pageSize: 10 })
    if (isLogin.value && member.value.id === id) {
      pointGifts.value.push(...data.list)
      data.list.forEach(loadGiftImage)
      giftTotal.value = data.total
      giftPage.value++
    }
  } catch {
    if (isLogin.value && member.value.id === id) pointsError.value = '礼品读取失败，请重试'
  } finally {
    pointsLoading.value = false
  }
}
const loadMoreGiftRecords = async () => {
  if (pointsLoading.value || !isLogin.value) return
  const id = member.value.id
  pointsLoading.value = true
  pointsError.value = ''
  try {
    const data = await offlineGiftHistory({ pageNo: giftRecordPage.value, pageSize: 10 })
    if (isLogin.value && member.value.id === id) {
      giftRecords.value.push(...data.list)
      giftRecordTotal.value = data.total
      giftRecordPage.value++
    }
  } catch {
    if (isLogin.value && member.value.id === id) pointsError.value = '兑换记录读取失败，请重试'
  } finally {
    pointsLoading.value = false
  }
}
const loadDetails = async () => {
  if (!isLogin.value) {
    clearDetails()
    return uni.navigateTo({ url: '/pages-user/login/login' })
  }
  if (loading.value || pointsLoading.value) return
  const id = member.value.id
  loading.value = true
  error.value = ''
  try {
    const [info] = await Promise.all([memberOperation(), loadGifts()])
    if (!isLogin.value || member.value.id !== id) return
    operationInfo.value = info
  } catch {
    if (isLogin.value && member.value.id === id) error.value = operationInfo.value ? '积分刷新失败，显示的余额可能不是最新' : '积分读取失败，请重试'
  } finally {
    loading.value = false
  }
}
onShow(loadDetails)
</script>

<style lang="scss" scoped>
@import './member-details.scss';
.points-balance {
  display: flex;
  flex-direction: column;
  gap: 16rpx;
  margin-bottom: 24rpx;
  padding: 32rpx;
  border: 1rpx solid #71363d;
  border-radius: 16rpx;
  background: linear-gradient(120deg, #291315, #1b1113);
  &__value {
    font-size: 60rpx;
    color: $text-color-base;
  }
  &__unit {
    margin-left: 12rpx;
    font-size: 24rpx;
  }
}
.gift-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20rpx;
}
.gift-card {
  overflow: hidden;
  border: 1rpx solid $border-color-light;
  border-radius: 12rpx;
  background: $bg-page;
  &__image,
  &__placeholder {
    width: 100%;
    height: 240rpx;
  }
  &__image {
    display: block;
  }
  &__placeholder {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 12rpx;
    background: $bg-color-grey;
    color: $text-color-assist;
    font-size: 22rpx;
  }
  &__info {
    display: flex;
    flex-direction: column;
    gap: 10rpx;
    padding: 18rpx;
  }
  &__name {
    font-size: 27rpx;
    overflow-wrap: anywhere;
  }
  &__points {
    color: #e8bc92;
    font-size: 28rpx;
  }
  &__unit {
    color: $text-color-assist;
    font-size: 22rpx;
  }
}
</style>
