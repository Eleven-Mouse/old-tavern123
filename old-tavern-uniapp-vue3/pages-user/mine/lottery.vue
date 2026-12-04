<template>
  <layout>
    <view class="lottery-page">
      <uv-navbar :fixed="false" title="抽奖记录" left-arrow @leftClick="$onClickLeft" />
      <view class="content">
        <text class="eyebrow">OLD TAVERN · 幸运时刻</text>
        <text class="caption">中奖权益可用于下次消费，永久有效，不可兑换现金。</text>
        <text class="caption">订单实际到账金额达到有效顾客人数 × 98 元时，符合条件的顾客可在到账后 10 分钟内抽奖。</text>
        <view v-if="loading && !records.length" class="empty">正在加载抽奖记录…</view>
        <view v-else-if="error && !records.length" class="empty"><text>{{ error }}</text><button class="secondary" @tap="load(true)">重新加载</button></view>
        <view v-else-if="!records.length" class="empty">暂无符合条件的抽奖机会或记录</view>
        <view v-for="item in records" :key="item.id" class="record">
          <view class="row"><text>订单 {{ item.orderNo }}</text><text class="state">{{ label(item) }}</text></view>
          <text v-if="item.status === 'PENDING' && remaining(item) > 0" class="caption">剩余 {{ clock(item) }}</text>
          <text v-if="item.status === 'WON'" class="prize">¥{{ item.prizeAmount }}</text>
          <text v-if="item.status === 'WON' && item.grantStatus !== 'DONE'" class="caption">奖励发放中，请稍后查看</text>
          <view v-if="drawing === item.id" class="draw-animation"><view class="draw-spinner" /><text>正在抽取，请稍候…</text></view>
          <button v-if="item.status === 'PENDING' && remaining(item) > 0" class="primary" :disabled="drawing !== null" :loading="drawing === item.id" @tap="draw(item)">立即抽奖</button>
        </view>
        <view v-if="error && records.length" class="empty"><text>{{ error }}</text><button class="secondary" @tap="load(false)">重试</button></view>
        <button v-if="records.length < total && !error" class="secondary" :loading="loading" :disabled="loading" @tap="load(false)">加载更多</button>
      </view>
    </view>
  </layout>
</template>

<script setup>
import { ref, watch } from 'vue'
import { onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { consumptionLotteryPage, consumptionLotteryDraw } from '@/api/user'
import { useMainStore } from '@/store/store'
const main = useMainStore()
const records = ref([]), total = ref(0), page = ref(1), loading = ref(false), error = ref(''), drawing = ref(null), now = ref(Date.now())
let timer = null, generation = 0
const stop = () => { if (timer) clearInterval(timer); timer = null }
watch(() => [main.isLogin, main.member?.id], () => { generation++; records.value = []; total.value = 0; page.value = 1; loading.value = false; drawing.value = null; if (main.isLogin) load(true) })
onShow(() => { stop(); generation++; records.value = []; total.value = 0; page.value = 1; loading.value = false; drawing.value = null; if (!main.isLogin) { uni.navigateTo({ url: '/pages-user/login/login' }); return }; timer = setInterval(() => { now.value = Date.now() }, 1000); load(true) })
onHide(() => { stop(); generation++ })
onUnload(() => { stop(); generation++ })
const remaining = item => Math.max(0, item.remainingMillis - (now.value - item.receivedAt))
const label = item => item.status === 'WON' ? '已中奖' : item.status === 'EXPIRED' || remaining(item) <= 0 ? '已过期' : '待抽奖'
const clock = item => { const seconds = Math.ceil(remaining(item) / 1000); return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}` }
const load = async reset => {
  if (loading.value) return
  const request = generation, memberId = main.member?.id
  loading.value = true; error.value = ''
  if (reset) { records.value = []; total.value = 0; page.value = 1 }
  try {
    const data = await consumptionLotteryPage({ pageNo: page.value, pageSize: 20 })
    if (request !== generation || memberId !== main.member?.id || !main.isLogin) return
    const receivedAt = Date.now()
    records.value.push(...data.list.map(item => ({ ...item, receivedAt }))); total.value = data.total; page.value++
  } catch (e) { if (request === generation) error.value = '抽奖记录加载失败，请重试' } finally { if (request === generation) loading.value = false }
}
const draw = async item => {
  if (drawing.value !== null || remaining(item) <= 0) return
  const request = generation, memberId = main.member?.id
  drawing.value = item.id
  try {
    const result = await consumptionLotteryDraw(item.id)
    if (request !== generation || memberId !== main.member?.id || !main.isLogin) return
    Object.assign(item, result, { receivedAt: Date.now() })
  } catch (e) { if (request === generation) uni.showToast({ title: '抽奖未完成，请刷新重试', icon: 'none' }) } finally { if (request === generation) drawing.value = null }
}
</script>

<style scoped>
.lottery-page { min-height: 100vh; background: #100d0e; color: #f3e7dd; }
.content { padding: 34rpx; display: flex; flex-direction: column; gap: 24rpx; }
.eyebrow { color: #e6b68e; font-size: 30rpx; letter-spacing: 3rpx; }
.caption { color: #b9a7a1; font-size: 24rpx; }
.record { padding: 28rpx; border: 1rpx solid #49363a; border-radius: 20rpx; background: #201719; display: flex; flex-direction: column; gap: 20rpx; }
.row { display: flex; justify-content: space-between; gap: 16rpx; font-size: 26rpx; }
.state, .prize { color: #e8bc92; }.prize { font-size: 48rpx; font-weight: bold; }
.primary, .secondary { margin: 0; border-radius: 40rpx; font-size: 26rpx; }
.primary { color: #fff; background: #a42c3e; }.secondary { color: #e8bc92; background: #302124; }
.empty { color: #b9a7a1; text-align: center; padding: 36rpx 0; }
.draw-animation { display: flex; align-items: center; gap: 16rpx; color: #e8bc92; font-size: 26rpx; }
.draw-spinner { width: 32rpx; height: 32rpx; border: 4rpx solid #49363a; border-top-color: #e8bc92; border-radius: 50%; animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }
</style>
