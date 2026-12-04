<template>
  <view class="page staff-page">
    <view class="card">
      <image class="login-crest" src="/static/tavern/crest.png" />
      <text class="staff-kicker">OLD TAVERN · STAFF ONLY</text>
      <text class="brand">旧约酒馆</text>
      <text class="subtitle">服务员工作台</text>
      <input v-model.trim="username" placeholder="员工账号" />
      <input v-model="password" password placeholder="密码" />
      <button class="staff-primary" :loading="loading" :disabled="loading" @tap="login">
        进入服务工作台
      </button>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { staffLogin } from '@/api/staff'

const username = ref('')
const password = ref('')
const loading = ref(false)

const login = async () => {
  if (!username.value || !password.value)
    return uni.showToast({ title: '请输入账号和密码', icon: 'none' })
  loading.value = true
  try {
    const result = await staffLogin({ username: username.value, password: password.value })
    uni.setStorageSync('staffUserId', result.userId)
    uni.setStorageSync('staffAccessToken', result.accessToken)
    uni.reLaunch({ url: '/pages/workbench/index' })
  } catch (error) {
    // 业务错误（带 code）已由请求封装 toast，这里只补网络层失败无提示的问题
    if (!error?.code) uni.showToast({ title: '登录失败，请检查网络后重试', icon: 'none' })
  } finally {
    loading.value = false
  }
}
</script>

<style lang="scss" scoped>
.page {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-height: 100vh;
  padding: 160rpx 32rpx 0;
  background: var(--gothic-page-bg);
}
.card {
  display: flex;
  flex-direction: column;
  gap: 32rpx;
  width: 640rpx;
  padding: 48rpx 40rpx;
  border: 1rpx solid var(--gothic-border);
  border-top: 4rpx solid var(--gothic-gold);
  border-radius: 12rpx;
  background: var(--gothic-card-bg);
  box-shadow: var(--gothic-shadow);
}
.brand {
  color: var(--gothic-text);
  font-size: 46rpx;
  font-weight: 600;
  text-align: center;
  letter-spacing: 6rpx;
}
.subtitle {
  margin-bottom: 16rpx;
  color: var(--gothic-gold-text);
  font-size: 26rpx;
  text-align: center;
  letter-spacing: 2rpx;
}
input {
  height: 88rpx;
  padding: 0 24rpx;
  color: var(--gothic-text);
  border: 1rpx solid var(--gothic-border);
  border-radius: 8rpx;
  background: var(--gothic-card-sub-bg);
  transition: border-color 0.2s;

  &:focus {
    border-color: var(--gothic-gold);
  }
}
button {
  height: 88rpx;
  line-height: 88rpx;
  border-radius: 8rpx;
  font-size: 30rpx;

  &::after {
    border: none;
  }
}

.page.staff-page {
  justify-content: center;
  padding: 80rpx 28rpx;
}
.page .card {
  box-sizing: border-box;
  width: 100%;
  max-width: 420px;
  padding: 48rpx 32rpx;
  border-radius: 28rpx;
  border-top-color: var(--staff-primary);
}
.page .brand {
  font-size: 44rpx;
}
.page input {
  box-sizing: border-box;
  width: 100%;
  min-height: 48px;
  border-radius: 16rpx;
}
.page .subtitle {
  margin-bottom: 16rpx;
}
.page .staff-primary {
  min-height: 48px;
}
.login-crest { align-self: center; width: 110rpx; height: 110rpx; }
.page .card { border-radius: 16rpx; background: linear-gradient(145deg, #33251e, var(--gothic-card-bg)); }
.page .staff-kicker { text-align: center; color: var(--gothic-gold-text); }
</style>
