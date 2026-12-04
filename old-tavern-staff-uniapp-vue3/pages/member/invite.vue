<template>
  <view class="invite-page staff-page">
    <view class="invite-card">
      <text class="title">新客引导绑定</text>
      <text>仅无历史付款消费的新客可首次绑定。由顾客本人登录确认，不能代客绑定或更换原归属。</text>
      <button :disabled="busy" :loading="busy" @tap="generate">生成一次性引导码</button>
      <template v-if="invitation && !expired">
        <image v-if="image" :src="image" mode="widthFix" class="code" />
        <text selectable class="token">{{ invitation.token }}</text>
        <text>有效至 {{ invitation.expiresAt }}，仅供一位新客使用。</text>
        <text v-if="!image"
          >小程序码暂未生成。顾客可打开点单小程序“我的→确认服务员工”，手动输入上方引导码。</text
        >
      </template>
      <text v-if="expired">引导码已过期，请重新生成。</text>
      <text v-if="error" class="error">{{ error }}</text>
    </view>
  </view>
</template>
<script setup>
import { ref } from 'vue'
import { onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { staffIssueCustomerInvitation, staffCustomerInvitationCode } from '@/api/staff'
const invitation = ref(null),
  image = ref(''),
  busy = ref(false),
  error = ref(''),
  expired = ref(false)
let generation = 0,
  timer,
  credential = '',
  visible = true
const updateExpiry = () => {
  expired.value =
    !!invitation.value &&
    Date.now() >= new Date(invitation.value.expiresAt.replace(/-/g, '/')).getTime()
}
const generate = async () => {
  if (busy.value) return
  const request = ++generation,
    identity = uni.getStorageSync('staffAccessToken')
  credential = identity
  busy.value = true
  error.value = ''
  invitation.value = null
  image.value = ''
  expired.value = false
  try {
    const data = await staffIssueCustomerInvitation()
    if (request !== generation || !visible || identity !== uni.getStorageSync('staffAccessToken'))
      return
    invitation.value = data
    try {
      const code = await staffCustomerInvitationCode(data.token)
      if (request === generation && visible && identity === uni.getStorageSync('staffAccessToken'))
        image.value = `data:image/png;base64,${code}`
    } catch {
      if (request === generation)
        error.value = '小程序码生成失败，可使用引导码手动确认；不会自动绑定。'
    }
  } catch (e) {
    if (request === generation)
      error.value = e.message || '生成失败，请确认已绑定门店且具有新客引导权限'
  } finally {
    if (request === generation) busy.value = false
    updateExpiry()
  }
}
const stop = () => {
  visible = false
  generation++
  busy.value = false
  clearInterval(timer)
}
onShow(() => {
  visible = true
  if (credential && credential !== uni.getStorageSync('staffAccessToken')) {
    invitation.value = null
    image.value = ''
  }
  updateExpiry()
  clearInterval(timer)
  timer = setInterval(updateExpiry, 1000)
})
onHide(stop)
onUnload(stop)
</script>
<style lang="scss" scoped>
.invite-page {
  min-height: 100vh;
  padding: 32rpx;
  background: var(--gothic-page-bg);
  color: var(--gothic-text);
}
.invite-card {
  padding: 32rpx;
  display: flex;
  flex-direction: column;
  gap: 24rpx;
  border: 1rpx solid var(--gothic-border);
  background: var(--gothic-card-bg);
}
.title {
  font-size: 36rpx;
  font-weight: bold;
}
.code {
  width: 420rpx;
  max-width: 100%;
  align-self: center;
}
.token {
  font-size: 32rpx;
  word-break: break-all;
}
.error {
  color: #d98670;
}

.invite-page.staff-page {
  padding: 32rpx 28rpx 48rpx;
}
.invite-page .invite-card {
  padding: 28rpx;
  border-radius: 24rpx;
  border-color: var(--gothic-border-light);
  box-shadow: var(--staff-shadow);
  font-size: 26rpx;
  line-height: 1.7;
}
.invite-page button {
  min-height: 44px;
  color: var(--staff-on-primary);
  background: var(--staff-primary);
}
.invite-page .title {
  font-size: 36rpx;
  font-weight: 700;
}
.invite-page .token {
  padding: 20rpx;
  border-radius: 16rpx;
  background: var(--gothic-card-sub-bg);
}
</style>
