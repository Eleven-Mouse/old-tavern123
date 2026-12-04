<template>
  <ContentWrap>
    <el-alert title="短信和微信服务通知需先在平台完成通道配置；通道不可用时请保留应用内弹窗。" type="warning" :closable="false" class="mb-16px" />
    <el-form v-loading="loading" label-width="140px" :model="form">
      <el-form-item label="门店"><el-select v-model="form.shopId" class="!w-300px" @change="load"><el-option v-for="shop in shops" :key="shop.id" :label="shop.name" :value="shop.id" /></el-select></el-form-item>
      <el-form-item label="应用内弹窗"><el-switch v-model="form.popupNotificationEnabled" /></el-form-item>
      <el-form-item label="短信通知"><el-switch v-model="form.smsNotificationEnabled" /></el-form-item>
      <el-form-item label="微信服务通知"><el-switch v-model="form.wechatNotificationEnabled" /></el-form-item>
      <el-form-item label="订单提醒"><el-switch v-model="form.orderReminderEnabled" /></el-form-item>
      <el-form-item label="备份提醒"><el-switch v-model="form.backupReminderEnabled" /></el-form-item>
      <el-form-item><el-button type="primary" :loading="saving" @click="submit">保存</el-button></el-form-item>
    </el-form>
  </ContentWrap>
</template>

<script setup lang="ts" name="SystemSettingNotification">
import * as Api from '@/api/mall/store/operationSetting'
import { getShopList, type ShopVO } from '@/api/mall/store/shop'

const message = useMessage()
const shops = ref<ShopVO[]>([])
const loading = ref(false)
const saving = ref(false)
const form = reactive<Api.OperationSetting>({ shopId: 0, openingTime: '10:00', closingTime: '22:00', orderReminderEnabled: true, backupReminderEnabled: true, currencyUnit: 'CNY', popupNotificationEnabled: true, smsNotificationEnabled: false, wechatNotificationEnabled: false })
const load = async () => { if (!form.shopId) return; loading.value = true; try { Object.assign(form, await Api.get(form.shopId)) } finally { loading.value = false } }
const submit = async () => { saving.value = true; try { await Api.save(form); message.success('通知配置已保存') } finally { saving.value = false } }
onMounted(async () => { shops.value = await getShopList(); form.shopId = shops.value[0]?.id || 0; await load() })
</script>
