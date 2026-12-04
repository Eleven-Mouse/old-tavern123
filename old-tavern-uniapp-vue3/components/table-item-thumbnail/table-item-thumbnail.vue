<template>
  <view class="table-item-thumbnail">
    <image v-if="src && !failed" class="table-item-thumbnail__image" :src="src" mode="aspectFill" @error="failed = true" />
    <text v-else class="table-item-thumbnail__placeholder" @tap.stop="load">{{ failed ? '图片重试' : '图片加载中' }}</text>
  </view>
</template>
<script setup>
import { ref, watch, onUnmounted } from 'vue'
import { useMainStore } from '@/store/store'
import { VUE_APP_API_URL } from '@/config'
import cookie from '@/utils/cookie'
const props = defineProps({ itemId: { type: [String, Number], required: true }, image: { type: String, default: '' }, member: { type: Boolean, default: false } })
const main = useMainStore()
const src = ref('')
const failed = ref(false)
let generation = 0
const load = () => {
  const current = ++generation
  const table = main.tableInfo || {}
  src.value = ''
  failed.value = false
  const token = props.member ? cookie.get('accessToken') : table.sessionToken
  if ((!props.member && !table.tableId) || !token || !props.itemId || !props.image) { failed.value = true; return }
  uni.downloadFile({
    url: props.member ? `${VUE_APP_API_URL}/dine-order/member-item-thumbnail/${encodeURIComponent(props.itemId)}`
      : `${VUE_APP_API_URL}/dine-order/table-item-thumbnail/${encodeURIComponent(table.tableId)}/${encodeURIComponent(props.itemId)}`,
    header: props.member ? { Authorization: 'Bearer ' + token } : { 'X-Table-Session': token },
    success: result => {
      if (current !== generation) return
      if (result.statusCode === 200 && result.tempFilePath) src.value = result.tempFilePath
      else { failed.value = true; console.warn('订单缩略图加载失败', props.itemId, result.statusCode) }
    },
    fail: () => { if (current === generation) { failed.value = true; console.warn('订单缩略图加载失败', props.itemId) } }
  })
}
watch(() => [props.itemId, props.image, props.member, main.member?.id, main.token, main.tableInfo?.tableId, main.tableInfo?.sessionToken].join('|'), load, { immediate: true })
onUnmounted(() => { generation++ })
</script>
<style scoped>
.table-item-thumbnail { display: flex; overflow: hidden; align-items: center; justify-content: center; background: #30251e; }
.table-item-thumbnail__image { width: 100%; height: 100%; }
.table-item-thumbnail__placeholder { color: #b8aea1; font-size: 18rpx; text-align: center; }
</style>
