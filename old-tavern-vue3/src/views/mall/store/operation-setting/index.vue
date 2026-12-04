<template>
  <ContentWrap>
    <el-form v-loading="loading" label-width="120px" :model="form">
      <el-form-item label="营业开始"><el-time-picker v-model="form.openingTime" :clearable="false" value-format="HH:mm" format="HH:mm" placeholder="开始时间" /></el-form-item>
      <el-form-item label="营业结束"><el-time-picker v-model="form.closingTime" :clearable="false" value-format="HH:mm" format="HH:mm" placeholder="结束时间" /><span v-if="form.closingTime < form.openingTime" class="ml-12px">次日结束</span></el-form-item>
      <el-form-item label="营业日分界"><el-time-picker v-model="form.businessDayStart" disabled :clearable="false" value-format="HH:mm" format="HH:mm" placeholder="默认 06:00" /></el-form-item>
      <el-form-item label="订单提醒"><el-switch v-model="form.orderReminderEnabled" active-text="开启" inactive-text="关闭" /></el-form-item>
      <el-form-item label="备份提醒"><el-switch v-model="form.backupReminderEnabled" active-text="开启" inactive-text="关闭" /></el-form-item>
      <el-form-item><el-button v-hasPermi="['store:shop:update']" type="primary" :loading="saving" :disabled="loading || loadedShopId !== form.shopId" @click="submit">保存</el-button></el-form-item>
    </el-form>
    <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" />
  </ContentWrap>
</template>

<script setup lang="ts" name="StoreOperationSetting">
import * as Api from '@/api/mall/store/operationSetting'
import { getShopList } from '@/api/mall/store/shop'

const message = useMessage()
const loading = ref(false)
const saving = ref(false)
const form = reactive<Api.BusinessSchedule>({ shopId: 0, openingTime: '10:00', closingTime: '22:00', businessDayStart: '06:00', orderReminderEnabled: true, backupReminderEnabled: true, currencyUnit: 'CNY', popupNotificationEnabled: true, smsNotificationEnabled: false, wechatNotificationEnabled: false })
const loadedShopId = ref<number>()
const loadError = ref('')
let generation = 0
const load = async () => {
  const request = ++generation
  loadedShopId.value = undefined; loadError.value = ''
  loading.value = false
  if (!form.shopId) return
  const shopId = form.shopId
  loading.value = true
  try {
    const data = await Api.getBusinessSchedule(shopId)
    if (request !== generation || form.shopId !== shopId) return
    Object.assign(form, data, { businessDayStart: '06:00' }); loadedShopId.value = shopId
  } catch { if (request === generation) loadError.value = '营业设置读取失败，请刷新页面后重试。' }
  finally { if (request === generation) loading.value = false }
}
const submit = async () => {
  if (saving.value || loading.value || loadedShopId.value !== form.shopId) return
  if (!form.openingTime || !form.closingTime || form.businessDayStart !== '06:00') return message.warning('请填写营业时间和营业日分界')
  if (form.openingTime === form.closingTime) return message.warning('营业开始和结束时间不能相同')
  saving.value = true
  try { await Api.saveBusinessSchedule({ ...form }); message.success('运营设置已保存') } finally { saving.value = false }
}
onMounted(async () => {
  const shops = await getShopList()
  form.shopId = shops[0]?.id || 0
  await load()
})
onBeforeUnmount(() => { generation++ })
</script>
