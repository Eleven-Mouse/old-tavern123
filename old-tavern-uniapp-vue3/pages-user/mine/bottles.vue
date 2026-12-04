<template>
  <layout>
    <view class="bottles-page">
      <uv-navbar :fixed="false" title="我的存酒" left-arrow @leftClick="$onClickLeft" />
      <view class="bottles-content">
        <text class="hint">需要取酒时，请到前台出示本列表，由店长核对办理。</text>
        <text v-if="loading && !items.length" class="hint">正在加载…</text>
        <view v-if="error" class="hint">{{ error }} <button @tap="load(true)">重试</button></view>
        <text v-if="!loading && !error && !items.length" class="bottles-empty">暂无存酒记录</text>
        <view v-for="item in items" :key="item.id" class="bottle">
          <view class="bottle__photos">
            <view v-for="photoId in visiblePhotos(item.id)" :key="photoId">
              <image v-if="images[`${item.id}-${photoId}`]" class="bottle__image" :src="images[`${item.id}-${photoId}`]" mode="aspectFill" @tap="preview(item.id, photoId)" />
              <view v-else class="bottle__placeholder" @tap="loadImage(item.id, photoId)">图片加载失败，点击重试</view>
            </view>
            <view v-if="photoErrors[item.id]" class="bottle__placeholder" @tap="loadPhotos(item.id)">图片列表加载失败，点击重试</view>
          </view>
          <button v-if="(photoIds[item.id] || []).length > (photoVisible[item.id] || 0)" @tap="morePhotos(item.id)">加载更多照片</button>
          <view class="bottle__details">
            <text class="bottle__name">{{ item.name }}</text>
            <text>规格：{{ item.specification }}</text>
            <text>剩余：{{ item.remainingQuantity }} 瓶</text>
            <text>到期：{{ formatTime(item.expireTime) }}</text>
            <text v-if="item.expired" class="bottle__expired">已到期，请联系店方</text>
          </view>
        </view>
        <button v-if="items.length < total" :disabled="loading" @tap="load(false)">加载更多</button>
      </view>
    </view>
  </layout>
</template>

<script setup>
import { ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { onShow } from '@dcloudio/uni-app'
import { useMainStore } from '@/store/store'
import { myBottles, bottlePhotoIds } from '@/api/bottle'
import { VUE_APP_API_URL } from '@/config'
import cookie from '@/utils/cookie'

const { member, isLogin } = storeToRefs(useMainStore())
const items = ref([]), images = ref({}), photoIds = ref({}), photoErrors = ref({}), photoVisible = ref({}), total = ref(0), page = ref(1), loading = ref(false), error = ref('')
let generation = 0
const clear = () => { generation++; items.value = []; images.value = {}; photoIds.value = {}; photoErrors.value = {}; photoVisible.value = {}; total.value = 0; page.value = 1; loading.value = false; error.value = '' }
watch(() => [member.value.id, isLogin.value], clear)
const loadImage = (id, photoId) => {
  const current = generation
  uni.downloadFile({ url: `${VUE_APP_API_URL}/member/bottle-photos/${id}/${photoId}`, header: { Authorization: 'Bearer ' + cookie.get('accessToken') },
    success: result => { if (current === generation && result.statusCode === 200 && result.tempFilePath) images.value[`${id}-${photoId}`] = result.tempFilePath } })
}
const loadPhotos = async id => {
  const current = generation
  try {
    const ids = await bottlePhotoIds(id)
    if (current !== generation) return
    photoErrors.value[id] = false; photoIds.value[id] = ids; photoVisible.value[id] = 0
    morePhotos(id)
  } catch { if (current === generation) photoErrors.value[id] = true }
}
const visiblePhotos = id => (photoIds.value[id] || []).slice(0, photoVisible.value[id] || 0)
const morePhotos = id => {
  const ids = photoIds.value[id] || [], start = photoVisible.value[id] || 0
  const next = Math.min(start + 4, ids.length)
  photoVisible.value[id] = next
  ids.slice(start, next).forEach(photoId => loadImage(id, photoId))
}
const preview = (id, photoId) => {
  const urls = (photoIds.value[id] || []).map(key => images.value[`${id}-${key}`]).filter(Boolean)
  const current = images.value[`${id}-${photoId}`]
  if (current) uni.previewImage({ current, urls })
}
const formatTime = value => {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  const pad = n => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:00`
}
const load = async reset => {
  if (!isLogin.value) { clear(); return }
  if (loading.value) return
  if (reset) clear()
  const current = generation, identity = member.value.id
  loading.value = true; error.value = ''
  try {
    const result = await myBottles({ pageNo: page.value, pageSize: 10 })
    if (current !== generation || !isLogin.value || member.value.id !== identity) return
    items.value.push(...result.list); total.value = result.total; page.value++
    result.list.forEach(item => loadPhotos(item.id))
  } catch { if (current === generation) error.value = '存酒读取失败，请重试' }
  finally { if (current === generation) loading.value = false }
}
onShow(() => load(true))
</script>

<style lang="scss" scoped>
.bottles-page { position: relative; min-height: 100vh; background: $bg-page; color: $text-color-base; }
.bottles-content { padding: 28rpx; }
.hint { display: block; margin-bottom: 24rpx; color: $text-color-assist; font-size: 25rpx; }
.bottles-empty { position: absolute; top: 50%; left: 50%; transform: translate(-50%, -50%); color: $text-color-assist; font-size: 25rpx; white-space: nowrap; }
.bottle { display: flex; flex-direction: column; gap: 22rpx; padding: 22rpx; margin-bottom: 20rpx; border: 1rpx solid $border-color-light; border-radius: 12rpx; background: $bg-color; }
.bottle__photos { display: flex; gap: 12rpx; overflow-x: auto; }
.bottle__image, .bottle__placeholder { width: 170rpx; height: 170rpx; flex-shrink: 0; }
.bottle__placeholder { display: flex; align-items: center; text-align: center; color: $text-color-assist; font-size: 22rpx; }
.bottle__details { display: flex; flex-direction: column; gap: 10rpx; font-size: 24rpx; overflow-wrap: anywhere; }
.bottle__name { font-size: 30rpx; }
.bottle__expired { color: #e8bc92; }
</style>
