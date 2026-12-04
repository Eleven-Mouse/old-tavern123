<template>
  <layout>
    <uv-navbar :fixed="false" title="预约订座" left-arrow @leftClick="$onClickLeft" />
    <view class="reservation-page">
      <view class="notice">提交预约意向后由店员确认，不会立即锁定桌台或酒品。</view>
      <view class="card"><text class="label">预约内容</text><view class="types"><view v-for="item in types" :key="item.value" class="type" :class="{ active: form.reservationType === item.value }" @tap="form.reservationType = item.value">{{ item.label }}</view></view></view>
      <view v-if="needTable" class="card"><text class="label">选择桌台</text><view class="options"><view v-for="item in tables" :key="item.tableId" class="option" :class="{ active: form.tableId === item.tableId }" @tap="form.tableId = item.tableId"><text>{{ item.tableCode }}</text><text>{{ item.areaName || '大厅' }}</text></view></view></view>
      <view v-if="needProducts" class="card"><text class="label">预订酒品 / 套餐</text><view v-if="draftItems.length" class="product" v-for="(item, index) in draftItems" :key="`${item.id}-${item.valueStr}-${index}`"><view><text>{{ item.name }}</text><text class="spec" v-if="item.valueStr || item.itemRemark">{{ item.valueStr }}<text v-if="item.itemRemark"> · {{ item.itemRemark }}</text></text></view><text>x{{ item.number }} ￥{{ item.price }}</text></view><view v-else class="empty">尚未选择酒品或套餐</view><button class="select-product" @tap="selectProducts">去点单选择</button></view>
      <view class="card"><text class="label">到店日期</text><picker mode="date" :start="today" @change="changeDate"><view class="picker">{{ form.arriveDate }}</view></picker><text class="label mt">到店时间</text><picker mode="time" :value="form.arriveHour" @change="changeHour"><view class="picker">{{ form.arriveHour }}</view></picker><text class="label mt">人数（选填）</text><input v-model.number="form.partySize" type="number" placeholder="请输入到店人数" /><text class="label mt">联系方式（选填）</text><input v-model="form.contactMobile" type="number" maxlength="32" placeholder="方便店员联系您" /><text class="label mt">备注（选填）</text><textarea v-model="form.remark" maxlength="200" placeholder="如到店时间、特殊需求等" /></view>
      <button class="submit" :loading="saving" @tap="submit">提交预约</button>
    </view>
  </layout>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { useMainStore } from '@/store/store'
import { tableList } from '@/api/table'
import { reservationCreate } from '@/api/reservation'
import { clearReservationDraft, getReservationDraft } from '@/utils/reservation-draft'

const main = useMainStore()
const pad = value => String(value).padStart(2, '0')
const formatDate = date => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
const nextHour = new Date()
nextHour.setMinutes(0, 0, 0)
nextHour.setHours(nextHour.getHours() + 1)
const today = formatDate(new Date())
const types = [{ value: 1, label: '仅订桌台' }, { value: 2, label: '仅订酒品' }, { value: 3, label: '桌台 + 酒品' }]
const form = reactive({ reservationType: 1, tableId: undefined, arriveDate: today, arriveHour: `${pad(nextHour.getHours())}:00`, partySize: undefined, contactMobile: '', remark: '' })
const tables = ref([])
const draftItems = ref([])
const saving = ref(false)
const shopId = computed(() => main.tableInfo?.shopId || main.store?.id || 1)
const needTable = computed(() => form.reservationType === 1 || form.reservationType === 3)
const needProducts = computed(() => form.reservationType === 2 || form.reservationType === 3)

const load = async () => {
  try {
    const tableData = await tableList(shopId.value)
    tables.value = (tableData || []).filter(item => item.status === 0)
  } catch (error) {
    uni.showToast({ title: '预约数据加载失败，请稍后重试', icon: 'none' })
  }
}
const changeDate = event => { form.arriveDate = event.detail.value }
const changeHour = event => { form.arriveHour = `${event.detail.value.slice(0, 2)}:00` }
const loadDraft = () => { draftItems.value = getReservationDraft() }
const selectProducts = () => {
  uni.navigateTo({ url: `/pages-checkout/reservationMenu/index?shopId=${shopId.value}` })
}
const submit = async () => {
  const productItems = draftItems.value.map(item => ({ productId: item.id, name: item.name, spec: item.valueStr || '', count: item.number, price: item.price, remark: item.itemRemark || '' }))
  const arriveTime = new Date(`${form.arriveDate}T${form.arriveHour}:00`).getTime()
  if (needTable.value && !form.tableId) return uni.showToast({ title: '请选择桌台', icon: 'none' })
  if (needProducts.value && !productItems.length) return uni.showToast({ title: '请选择酒品或套餐', icon: 'none' })
  if (Number.isNaN(arriveTime) || arriveTime <= Date.now()) return uni.showToast({ title: '到店时间需晚于当前时间', icon: 'none' })
  saving.value = true
  try {
    await reservationCreate({ reservationType: form.reservationType, shopId: shopId.value, tableId: needTable.value ? form.tableId : undefined, arriveTime, partySize: form.partySize || undefined, productItems: needProducts.value ? JSON.stringify(productItems) : undefined, contactMobile: form.contactMobile || undefined, remark: form.remark || undefined })
    clearReservationDraft()
    uni.showToast({ title: '预约已提交，请等待确认', icon: 'success' })
    setTimeout(() => uni.navigateBack(), 1200)
  } finally { saving.value = false }
}
onMounted(load)
onShow(loadDraft)
</script>

<style lang="scss">
.reservation-page { min-height: 100vh; padding: 28rpx; background: $bg-page; color: $text-color-base; box-sizing: border-box; }
.notice, .card { margin-bottom: 22rpx; padding: 26rpx; border-radius: 20rpx; background: $bg-color; }
.notice { color: $text-color-assist; font-size: 24rpx; }
.label { display: block; margin-bottom: 18rpx; font-weight: 600; font-size: 28rpx; }.mt { margin-top: 24rpx; }
.types, .options { display: flex; flex-wrap: wrap; gap: 16rpx; }.type, .option { padding: 16rpx 22rpx; border: 1rpx solid $border-color; border-radius: 12rpx; font-size: 26rpx; }.option { display: flex; gap: 12rpx; }.active { border-color: $color-primary; color: $color-primary; }
.product { display: flex; align-items: center; justify-content: space-between; padding: 18rpx 0; border-bottom: 1rpx solid $border-color; font-size: 26rpx; }.spec, .empty { display: block; margin-top: 8rpx; color: $text-color-assist; font-size: 24rpx; }.select-product { margin-top: 20rpx; color: $color-on-primary; background: $color-primary; }
.picker, input, textarea { width: 100%; padding: 18rpx 0; border-bottom: 1rpx solid $border-color; box-sizing: border-box; color: $text-color-base; font-size: 28rpx; } textarea { height: 120rpx; }
.submit { margin-top: 12rpx; background: $color-primary; color: $color-on-primary; }
</style>
