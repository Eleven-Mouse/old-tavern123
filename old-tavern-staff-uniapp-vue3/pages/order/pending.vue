<template>
  <view class="staff-page">
    <text class="staff-heading">待提交请求</text>
    <text class="staff-caption">{{ online ? '网络已连接' : '当前离线' }} · 仅显示当前员工请求。未知结果请先查结果，不能换编号重下。</text>
    <view v-for="entry in entries" :key="entry.id" class="staff-card pending-card">
      <text>{{ entry.display.tableCode }} · {{ entry.display.items }}</text>
      <text>{{ new Date(entry.savedAt).toLocaleString() }}</text>
      <text>{{ labels[entry.state] }} {{ entry.reason }}</text>
      <text v-if="entry.result?.orderId">订单号 {{ entry.result.orderId }}</text>
      <button v-if="['SAVED', 'UNKNOWN', 'SENDING'].includes(entry.state)" class="staff-secondary" :disabled="busy" @tap="retry(entry)">查结果并重试原请求</button>
      <button v-if="!['DELIVERED', 'CANCELLED'].includes(entry.state)" class="staff-plain" :disabled="busy" @tap="cancelEntry(entry)">核实并取消本地草稿</button>
      <text v-if="entry.state === 'BLOCKED'" class="staff-caption">业务校验未通过，已停止自动补交。请先确认取消原请求，再重新选品；也可联系吧台人工点单。</text>
    </view>
    <text v-if="!entries.length">当前员工没有待处理请求。</text>
  </view>
</template>
<script setup>
import { ref } from 'vue'
import { onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { queue, queueLabels as labels } from '@/utils/offline-queue'
const entries = ref([]), online = ref(true), busy = ref(false)
const refresh = () => { entries.value = queue.list() }
const network = value => { online.value = value }
onShow(() => { refresh(); uni.$on('staff-offline-changed', refresh); uni.$on('staff-network', network); uni.getNetworkType({ success: r => { online.value = r.networkType !== 'none' } }) })
const detach = () => { uni.$off('staff-offline-changed', refresh); uni.$off('staff-network', network) }
onHide(detach); onUnload(detach)
const retry = async entry => { busy.value = true; try { await queue.flush(entry.id) } finally { busy.value = false; refresh() } }
const cancelEntry = entry => uni.showModal({ title: '核实原请求', content: '服务端若已收单将显示原订单；仅在确认未送达后取消草稿。取消成功后才能重新点单。', success: async r => {
  if (!r.confirm || busy.value) return
  busy.value = true
  try { await queue.cancelDraft(entry.id) } catch (e) { uni.showToast({ title: e.message, icon: 'none' }) }
  finally { busy.value = false; refresh() }
} })
</script>
<style scoped>.pending-card { display: flex; flex-direction: column; gap: 20rpx; padding: 24rpx; margin-top: 24rpx; }</style>
