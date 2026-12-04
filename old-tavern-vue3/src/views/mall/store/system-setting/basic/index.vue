<template>
  <ContentWrap>
    <el-alert title="店铺名称、电话和地址请在门店管理中维护；此处统一配置营业时间、货币单位和客户端首页轮播图。" type="info" :closable="false" class="mb-16px" />
    <el-form v-loading="loading" label-width="120px" :model="form">
      <el-form-item label="门店"><el-select v-model="form.shopId" :disabled="saving" class="!w-300px" @change="load"><el-option v-for="shop in shops" :key="shop.id" :label="shop.name" :value="shop.id" /></el-select><el-button link type="primary" class="ml-12px" @click="router.push('/store/shop')">编辑店铺信息</el-button></el-form-item>
      <el-form-item label="营业开始"><el-time-picker v-model="form.openingTime" :clearable="false" value-format="HH:mm" format="HH:mm" placeholder="开始时间" /></el-form-item>
      <el-form-item label="营业结束"><el-time-picker v-model="form.closingTime" :clearable="false" value-format="HH:mm" format="HH:mm" placeholder="结束时间" /><span v-if="form.closingTime < form.openingTime" class="ml-12px">次日结束</span></el-form-item>
      <el-form-item label="营业日分界"><el-time-picker v-model="form.businessDayStart" disabled :clearable="false" value-format="HH:mm" format="HH:mm" placeholder="默认 06:00" /><span class="ml-12px">统一06:00；分界前归前一营业日，分界起归当天。营业时间仍可设置，历史出品记录保留原归属。</span></el-form-item>
      <el-form-item label="货币单位"><el-select v-model="form.currencyUnit" class="!w-180px"><el-option label="人民币（CNY）" value="CNY" /><el-option label="美元（USD）" value="USD" /></el-select></el-form-item>
      <el-form-item label="首页轮播图"><el-button type="primary" plain @click="carouselDialogVisible = true">管理轮播图</el-button><span class="ml-12px text-[var(--el-text-color-secondary)]">支持按门店配置、启用和排序</span></el-form-item>
      <el-form-item label="线下商户收款码">
        <!-- 收款码不限张数；limit 仅需大于实际业务量，避免组件默认值 5 截断 -->
        <UploadImgs v-model="paymentCodes" :limit="999" :file-type="['image/jpeg', 'image/png']" drag />
        <span class="ml-12px text-[var(--el-text-color-secondary)]">支持多张（如微信/支付宝多码）；请仅上传与实际经营主体一致的商户收款码</span>
      </el-form-item>
      <el-form-item><el-button v-hasPermi="['store:shop:update']" type="primary" :loading="saving" :disabled="loading || loadedShopId !== form.shopId" @click="submit">保存</el-button></el-form-item>
    </el-form>
    <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" />
  </ContentWrap>
  <Dialog v-model="carouselDialogVisible" title="首页轮播图" width="1000px" max-height="650px" scroll>
    <ShopAds />
  </Dialog>
</template>

<script setup lang="ts" name="SystemSettingBasic">
import * as Api from '@/api/mall/store/operationSetting'
import { getShopList, type ShopVO } from '@/api/mall/store/shop'
import ShopAds from '@/views/mall/shop/ads/index.vue'
import * as PaymentCodeApi from '@/api/mall/store/offlinePaymentCode'

const message = useMessage()
const router = useRouter()
const shops = ref<ShopVO[]>([])
const loading = ref(false)
const saving = ref(false)
const carouselDialogVisible = ref(false)
const paymentCodes = ref<string[]>([])
const form = reactive<Api.BusinessSchedule>({ shopId: 0, openingTime: '10:00', closingTime: '22:00', businessDayStart: '06:00', orderReminderEnabled: true, backupReminderEnabled: true, currencyUnit: 'CNY', popupNotificationEnabled: true, smsNotificationEnabled: false, wechatNotificationEnabled: false })
const loadedShopId = ref<number>()
const loadError = ref('')
let generation = 0
const load = async () => {
  const request = ++generation
  loadedShopId.value = undefined; loadError.value = ''; paymentCodes.value = []
  loading.value = false
  if (!form.shopId) return
  const shopId = form.shopId
  loading.value = true
  try {
    const [setting, code] = await Promise.all([Api.getBusinessSchedule(shopId), PaymentCodeApi.get(shopId)])
    if (request !== generation || form.shopId !== shopId) return
    Object.assign(form, setting, { businessDayStart: '06:00' }); paymentCodes.value = PaymentCodeApi.parseCodes(code); loadedShopId.value = shopId
  } catch { if (request === generation) loadError.value = '基础配置读取失败，请重新选择门店后重试。' }
  finally { if (request === generation) loading.value = false }
}
const submit = async () => {
  if (saving.value || loading.value || loadedShopId.value !== form.shopId) return
  if (!form.openingTime || !form.closingTime || form.businessDayStart !== '06:00') return message.warning('请填写营业时间和营业日分界')
  if (form.openingTime === form.closingTime) return message.warning('营业开始和结束时间不能相同')
  const selected = { ...form }, code = JSON.stringify(paymentCodes.value)
  saving.value = true
  try { await Api.saveBusinessSchedule(selected); await PaymentCodeApi.save(selected.shopId, code); message.success('基础配置已保存') }
  finally { saving.value = false }
}
onMounted(async () => { shops.value = await getShopList(); form.shopId = shops.value[0]?.id || 0; await load() })
onBeforeUnmount(() => { generation++ })
</script>
