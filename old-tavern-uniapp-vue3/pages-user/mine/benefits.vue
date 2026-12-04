<template>
  <layout>
    <view class="member-page">
      <uv-navbar :fixed="false" title="权益与到期提醒" left-arrow @leftClick="$onClickLeft" />
      <view v-if="isLogin" class="member-content">
        <text v-if="loading" class="mine-description">正在加载会员权益…</text>
        <view v-else-if="error" class="mine-detail-block">
          <text>{{ error }}</text>
          <button class="mine-secondary-button" @tap="loadDetails">重新加载</button>
        </view>
        <view v-else class="member-panel">
          <view v-if="benefitSummary" class="mine-detail-block">
            <text class="mine-detail-block__title">会员礼遇</text>
            <text>会员等级：{{ benefitSummary.levelName }}</text>
            <text>可用促销权益：¥{{ benefitSummary.giftRemain || 0 }}</text>
            <text v-if="(benefitSummary.expiringGifts || []).length" class="mine-warning">
              {{ benefitSummary.expiringGifts.length }} 笔权益将在 7 天内到期
            </text>
            <text v-for="(gift, index) in benefitSummary.birthdayGifts" :key="index">
              {{ gift.reason }}：¥{{ gift.remainAmount }}，{{
                formatMemberTime(gift.expireTime)
              }}
              到期
            </text>
            <text class="mine-description">
              全单取消后，促销权益按原期限返还，过期部分不可用；历史订单来源缺失时请联系门店核对。
            </text>
          </view>
          <view v-else class="mine-detail-block">
            <text class="mine-description">暂未获取到会员权益，请点击重新加载。</text>
            <button class="mine-secondary-button" @tap="loadDetails">重新加载</button>
          </view>
          <view v-if="operationInfo" class="mine-detail-block">
            <text>会员折扣：{{ Number(operationInfo.discount) * 10 }} 折</text>
            <text>
              资格期限：{{
                operationInfo.expireTime
                  ? formatMemberTime(operationInfo.expireTime)
                  : '长期有效／普通会员'
              }}
            </text>
            <text v-if="operationInfo.tags?.length">
              服务偏好：{{ operationInfo.tags.join('、') }}
            </text>
            <text v-for="drink in operationInfo.drinks" :key="drink.id">
              {{ drink.name }}：剩余 {{ drink.remaining }} 杯，{{
                formatMemberTime(drink.expireTime)
              }}
              到期
            </text>
          </view>
          <view v-if="couponReminders.length" class="mine-detail-block">
            <text class="mine-detail-block__title">即将到期的优惠券</text>
            <text v-for="coupon in couponReminders" :key="coupon.id" class="mine-warning">
              {{ coupon.reason }}：{{ coupon.days === 0 ? '今天' : coupon.days + ' 天后' }}到期
            </text>
          </view>
          <view v-if="expiryPreferences" class="mine-detail-block">
            <text class="mine-detail-block__title">到期通知</text>
            <text class="mine-description">可随时开启或关闭。</text>
            <button
              v-if="expiryPreferences.smsAvailable || expiryPreferences.smsEnabled"
              class="mine-secondary-button"
              :disabled="expirySaving"
              @tap="toggleExpirySms"
            >
              {{ expiryPreferences.smsEnabled ? '关闭短信提醒' : '开启短信提醒' }}
            </button>
            <!-- #ifdef MP-WEIXIN -->
            <button
              v-if="expiryPreferences.wechatAvailable"
              class="mine-secondary-button"
              :disabled="expirySaving || expiryPreferences.wechatReady"
              @tap="subscribeExpiryWechat"
            >
              {{
                expiryPreferences.wechatReady ? '已订阅，等待一条到期提醒' : '订阅一次微信到期提醒'
              }}
            </button>
            <button
              v-if="expiryPreferences.wechatReady"
              class="mine-secondary-button"
              :disabled="expirySaving"
              @tap="saveExpiryPreference({ wechatAccepted: false })"
            >
              取消微信到期提醒
            </button>
            <!-- #endif -->
            <!-- #ifndef MP-WEIXIN -->
            <text v-if="expiryPreferences.wechatAvailable" class="mine-description">
              微信提醒请在微信小程序中主动订阅。
            </text>
            <!-- #endif -->
            <text
              v-if="!expiryPreferences.smsAvailable && !expiryPreferences.wechatAvailable"
              class="mine-description"
            >
              门店暂未启用对客通知，请留意页面到期提示。
            </text>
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
import { formatDateTime } from '@/utils/util'
import {
  memberBenefitSummary,
  memberOperation,
  memberCouponExpiryReminders,
  memberExpirySubscription,
  saveMemberExpirySubscription,
} from '@/api/user'

const { member, isLogin } = storeToRefs(useMainStore())
const formatMemberTime = (value) => formatDateTime(new Date(value))
const loading = ref(false)
const error = ref('')
const benefitSummary = ref(null)
const operationInfo = ref(null)
const couponReminders = ref([])
const expiryPreferences = ref(null)
const expirySaving = ref(false)
const clearDetails = () => {
  benefitSummary.value = null
  operationInfo.value = null
  couponReminders.value = []
  expiryPreferences.value = null
}
watch(() => member.value.id, clearDetails)
const loadDetails = async () => {
  if (!isLogin.value) {
    clearDetails()
    return uni.navigateTo({ url: '/pages-user/login/login' })
  }
  if (loading.value) return
  const id = member.value.id
  loading.value = true
  error.value = ''
  clearDetails()
  try {
    const [summary, operation, coupons, preferences] = await Promise.all([
      memberBenefitSummary(),
      memberOperation(),
      memberCouponExpiryReminders(),
      memberExpirySubscription(),
    ])
    if (!isLogin.value || member.value.id !== id) return
    benefitSummary.value = summary
    operationInfo.value = operation
    couponReminders.value = coupons || []
    expiryPreferences.value = preferences
  } catch {
    if (isLogin.value && member.value.id === id) error.value = '权益读取失败，请重试'
  } finally {
    loading.value = false
  }
}
onShow(loadDetails)
const saveExpiryPreference = async (data) => {
  if (expirySaving.value) return
  expirySaving.value = true
  try {
    await saveMemberExpirySubscription(data)
    expiryPreferences.value = await memberExpirySubscription()
    uni.showToast({ title: '设置已保存', icon: 'success' })
  } finally {
    expirySaving.value = false
  }
}
const toggleExpirySms = async () => {
  if (expirySaving.value) return
  const enabled = !expiryPreferences.value.smsEnabled
  if (enabled && !expiryPreferences.value.mobileBound)
    return uni.showToast({ title: '请先在个人资料中绑定手机号', icon: 'none' })
  if (enabled) {
    const { confirm } = await new Promise((resolve) =>
      uni.showModal({
        title: '开启到期短信',
        content: '将使用你已绑定的手机号发送权益和优惠券到期提醒，可随时关闭。是否开启？',
        success: resolve,
        fail: () => resolve({ confirm: false }),
      }),
    )
    if (!confirm) return
  }
  await saveExpiryPreference({ smsEnabled: enabled })
}
const subscribeExpiryWechat = () => {
  // #ifdef MP-WEIXIN
  if (expirySaving.value || !expiryPreferences.value?.wechatAvailable) return
  const templateId = expiryPreferences.value.templateId
  uni.requestSubscribeMessage({
    tmplIds: [templateId],
    success: async (result) => {
      if (result[templateId] === 'accept')
        await saveExpiryPreference({ wechatAccepted: true, templateId })
      else uni.showToast({ title: '未开启微信到期提醒', icon: 'none' })
    },
    fail: () => uni.showToast({ title: '订阅未完成，请稍后重试', icon: 'none' }),
  })
  // #endif
}
</script>

<style lang="scss" scoped>
@import './member-details.scss';
</style>
