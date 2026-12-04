<template>
  <layout>
    <uv-navbar :fixed="false" title="登录" left-arrow @leftClick="$onClickLeft" />
    <view class="login-page">
      <view class="login-page__title">欢迎来到旧约酒馆</view>
      <view class="login-page__subtitle">{{ mode === 'wechat' ? '微信登录无需提供手机号' : '手机号验证码登录' }}</view>
      <view v-if="mode === 'mobile'" class="login-page__form">
        <input class="login-page__input u-border-bottom" type="number" v-model="mobile" maxlength="11" placeholder="请输入手机号" />
        <view class="login-page__tips">未注册的手机号验证后自动创建账号</view>
        <view class="login-page__captcha-row">
          <input class="login-page__input login-page__input--captcha" type="number" v-model="captcha" maxlength="6" placeholder="请输入验证码" />
          <button class="login-page__code-btn" :disabled="!canSendCode" :loading="sending" @tap="getCaptcha">{{ captchaText }}</button>
        </view>
        <button type="primary" class="login-page__btn login-page__btn--submit" :class="{ 'login-page__btn--active': isChecked }" :disabled="busy" :loading="busy" @tap="submitMobile">登录</button>
      </view>
      <button v-if="mode === 'wechat'" type="primary" class="login-page__wechat-btn" :disabled="busy" :loading="busy" @tap="submitWechat">{{ error ? '重试微信登录' : '微信一键登录' }}</button>
      <view class="login-page__agreement">
        <radio :checked="isChecked" @tap.stop="toggleAgreement" />
        我已阅读并同意
        <text class="login-page__link" @tap="serv(29, '用户协议')">《用户协议》</text>与
        <text class="login-page__link" @tap="serv(30, '隐私政策')">《隐私政策》</text>
      </view>
      <view v-if="error" role="alert" class="login-page__tips">{{ error }}</view>
      <button v-if="isWechatPlatform" class="login-page__secondary" @tap="chooseMode(mode === 'wechat' ? 'mobile' : 'wechat')">{{ mode === 'wechat' ? '手机号验证码登录' : '返回微信登录' }}</button>
      <button v-if="busy && mode === 'wechat'" class="login-page__secondary" @tap="chooseMode('wechat')">取消本次登录</button>
      <button class="login-page__secondary" @tap="manualOrder">联系服务员人工点单 / 纸质菜单</button>
      <view v-if="profileGuide" class="login-page__guide-mask">
        <view class="login-page__guide">
          <view class="login-page__guide-title">完善头像和昵称</view>
          <view class="login-page__guide-tip">仅用于会员资料展示，可随时在“用户设置”中修改，也可以跳过。</view>
          <button class="login-page__guide-avatar" open-type="chooseAvatar" @chooseavatar="onGuideAvatar" :disabled="guideBusy">
            <image v-if="guideAvatar || guideExistingAvatar" :src="guideAvatar || resolveImageUrl(guideExistingAvatar)" class="login-page__guide-avatar-img" mode="aspectFill" />
            <text v-else>点击选择微信头像</text>
          </button>
          <input type="nickname" v-model="guideNickname" class="login-page__guide-input" placeholder="点击填入微信昵称"
            @change="guideNickname = $event.detail.value" @blur="guideNickname = $event.detail.value"
            placeholder-class="login-page__guide-placeholder" :disabled="guideBusy" />
          <button type="primary" class="login-page__guide-confirm" :loading="guideBusy" :disabled="guideBusy" @tap="confirmGuide">确认使用</button>
          <button class="login-page__guide-skip" :disabled="guideBusy" @tap="finishGuide">跳过，直接进入</button>
        </view>
      </view>
    </view>
  </layout>
</template>

<script setup>
import { ref, computed, onUnmounted } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { smsSend, userLogin } from '@/api/auth'
import { updateMemberProfile } from '@/api/user'
import { VUE_APP_UPLOAD_URL } from '@/config'
import { resolveImageUrl } from '@/utils/image'
import { useMainStore } from '@/store/store'
import { loginWithWechat, cancelWechatLogin, saveMemberLogin, returnAfterMemberLogin } from '@/utils/member-login'
import { mobile as isMobile } from '@/uni_modules/uv-ui-tools/libs/function/test'

let isWechatPlatform = false
// #ifdef MP-WEIXIN
isWechatPlatform = true
// #endif
const mode = ref(isWechatPlatform ? 'wechat' : 'mobile')
const mobile = ref(''), captcha = ref(''), isChecked = ref(false), error = ref('')
const busy = ref(false), sending = ref(false), seconds = ref(0)
// 按会员资料完整性提示补充，跳过不影响点单，下次登录仍可补充。
const profileGuide = ref(false), guideAvatar = ref(''), guideExistingAvatar = ref(''), guideNickname = ref(''), guideBusy = ref(false)
let timer = null, version = 0, disposed = false
const captchaText = computed(() => seconds.value > 0 ? `${seconds.value}秒后重试` : '获取验证码')
const canSendCode = computed(() => isMobile(mobile.value) && isChecked.value && !sending.value && seconds.value === 0)
const message = e => e?.msg || e?.data?.msg || e?.message || (String(e?.errMsg || '').includes('cancel') ? '已取消，可重试或选择其他方式' : '登录未完成，请检查网络后重试')
const acceptAgreement = () => {
  if (!isChecked.value) { error.value = '请先阅读并勾选用户协议与隐私政策'; return false }
  uni.setStorageSync('login-agreement-accepted', true)
  return true
}
const chooseMode = selected => {
  version += 1
  cancelWechatLogin()
  busy.value = false
  error.value = ''
  mode.value = selected
}
const toggleAgreement = () => {
  isChecked.value = !isChecked.value
  if (!isChecked.value) {
    uni.removeStorageSync('login-agreement-accepted')
    chooseMode(mode.value)
  }
}
const submitWechat = async () => {
  if (busy.value || !acceptAgreement()) return
  const current = ++version
  busy.value = true; error.value = ''
  try {
    const data = await loginWithWechat()
    if (!disposed && current === version && !maybeShowProfileGuide(data)) returnAfterMemberLogin()
  } catch (e) { if (!disposed && current === version) error.value = message(e) }
  finally { if (!disposed && current === version) busy.value = false }
}
const maybeShowProfileGuide = data => {
  if (!isWechatPlatform) return false
  const info = data?.userInfo || {}
  const nickname = info.nickname?.trim() || ''
  if (info.avatar?.trim() && nickname && nickname !== '微信用户') return false
  guideAvatar.value = ''
  guideExistingAvatar.value = info.avatar || ''
  guideNickname.value = nickname === '微信用户' ? '' : nickname
  profileGuide.value = true
  return true
}
const onGuideAvatar = event => { guideAvatar.value = event.detail.avatarUrl }
const uploadGuideAvatar = () => new Promise((resolve, reject) => {
  uni.uploadFile({
    url: VUE_APP_UPLOAD_URL, filePath: guideAvatar.value, name: 'file',
    header: { Authorization: 'Bearer ' + (uni.getStorageSync('accessToken') || '') },
    success: response => {
      try {
        const result = JSON.parse(response.data)
        if (response.statusCode !== 200 || result.code !== 0 || typeof result.data !== 'string') throw new Error('头像上传失败')
        resolve(result.data)
      } catch (error) { reject(error) }
    },
    fail: () => reject(new Error('头像上传失败，请重试'))
  })
})
const finishGuide = () => {
  profileGuide.value = false
  if (!disposed) returnAfterMemberLogin()
}
const confirmGuide = async () => {
  if (guideBusy.value) return
  guideBusy.value = true
  try {
    const data = {}
    if (guideAvatar.value) data.avatar = await uploadGuideAvatar()
    const nickname = guideNickname.value?.trim()
    if (nickname && nickname !== useMainStore().member.nickname) data.nickname = nickname
    if (Object.keys(data).length) {
      await updateMemberProfile(data)
      useMainStore().SET_MEMBER({ ...useMainStore().member, ...data })
    }
    finishGuide()
  } catch (e) {
    // 保存失败不阻断进入点单，提示后留在当前弹层可重试或跳过
    if (!disposed) uni.showToast({ title: message(e) + '，可重试或稍后在用户设置中补充', icon: 'none' })
  } finally { guideBusy.value = false }
}
const getCaptcha = async () => {
  if (!canSendCode.value || !acceptAgreement()) return
  sending.value = true; error.value = ''
  try {
    await smsSend({ mobile: mobile.value, scene: 1 })
    if (disposed) return
    seconds.value = 60
    timer = setInterval(() => {
      seconds.value -= 1
      if (seconds.value <= 0) { clearInterval(timer); timer = null }
    }, 1000)
    uni.showToast({ title: '已提交短信发送请求', icon: 'none' })
  } catch (e) { if (!disposed) error.value = message(e) }
  finally { if (!disposed) sending.value = false }
}
const submitMobile = async () => {
  if (busy.value || !acceptAgreement()) return
  if (!isMobile(mobile.value) || !/^\d{6}$/.test(captcha.value)) { error.value = '请输入正确手机号和6位验证码'; return }
  cancelWechatLogin()
  const current = ++version, expectedToken = uni.getStorageSync('accessToken') || ''
  busy.value = true; error.value = ''
  try {
    const data = await userLogin({ mobile: mobile.value, code: captcha.value, from: isWechatPlatform ? 'routine' : 'h5' })
    if (disposed || current !== version) return
    saveMemberLogin(data, expectedToken)
    returnAfterMemberLogin()
  } catch (e) { if (!disposed && current === version) error.value = message(e) }
  finally { if (!disposed && current === version) busy.value = false }
}
const manualOrder = () => uni.showModal({ title: '人工点单', content: '无需提供手机号，您可以联系店内服务员人工点单或索取纸质菜单。', showCancel: false })
const serv = (id, name) => uni.navigateTo({ url: `/pages-user/mine/content?id=${id}&name=${encodeURIComponent(name)}` })
onLoad(() => {
  if (!uni.getStorageSync('privacy-notice-read')) uni.showModal({ title: '隐私提示', content: '微信登录用于识别会员，无需手机号；也可使用短信验证码登录或选择人工点单。请阅读用户协议与隐私政策后主动选择。', showCancel: false, success: result => { if (result.confirm) uni.setStorageSync('privacy-notice-read', true) } })
})
onUnmounted(() => { disposed = true; version += 1; cancelWechatLogin(); if (timer) clearInterval(timer) })
</script>

<style lang="scss" scoped>
$login-title-size: 60rpx;
$login-input-height: 100rpx;
$login-btn-font-size: 30rpx;
$login-btn-padding-y: 12rpx;
$login-submit-margin-top: 40rpx;
$login-wechat-btn-bg: #1aad19;
$login-wechat-icon-width: 36rpx;
$login-wechat-icon-height: 30rpx;
$login-agreement-font-size: 20rpx;
$login-agreement-padding-y: 20rpx;
$login-agreement-padding-x: 40rpx;

.login-page {
	--login-input-height: #{$login-input-height};
	--login-btn-font-size: #{$login-btn-font-size};

	background-color: $bg-page;
	font-size: $font-size-base;
	position: relative;
	height: 100%;

	&__form {
		width: 100%;
		box-sizing: border-box;
		margin: 0 auto;
	}

	&__title {
		text-align: left;
		font-size: $login-title-size;
		font-weight: 500;
		margin-bottom: 16rpx;
	}

	&__subtitle {
		margin-bottom: 40rpx;
		color: $text-color-assist;
		font-size: 28rpx;
	}

	&__input {
		text-align: left;
		margin-bottom: 10rpx;
		padding-bottom: 6rpx;

		&--captcha {
			height: var(--login-input-height);
		}
	}

	&__tips {
		color: $text-color-assist;
		margin: 8rpx 0 60rpx;
	}

	&__captcha-row {
		display: flex;
		align-items: center;
		gap: 16rpx;
		.login-page__input { flex: 1; min-width: 0; }
	}

	&__btn {
		height: var(--login-input-height);
		border: none;
		font-size: var(--login-btn-font-size);
		padding: $login-btn-padding-y 0;
		background-color: $bg-color-primary;
		color: $text-color-light-muted;

		&::after {
			border: none;
		}

		&--active {
			background-color: $color-primary;
			color: $color-on-primary;
		}

		&--submit {
			margin-top: $login-submit-margin-top;
		}
	}

	&__wechat-btn {
		width: 100%;
		border-radius: 50rem;
		display: flex;
		align-items: center;
		justify-content: center;
		padding: 10rpx 0;
		text-align: center;
		background-color: $login-wechat-btn-bg !important;

		image {
			width: $login-wechat-icon-width;
			height: $login-wechat-icon-height;
			margin-right: 10rpx;
			vertical-align: middle;
		}
	}

	&__agreement {
		display: flex;
		align-items: center;
		justify-content: center;
		padding: $login-agreement-padding-y $login-agreement-padding-x;
		font-size: $login-agreement-font-size;
		color: $text-color-assist;
	}

	&__link {
		color: $text-color-assist;
	}

	&__guide-mask {
		position: fixed;
		top: 0;
		left: 0;
		right: 0;
		bottom: 0;
		z-index: 999;
		display: flex;
		align-items: center;
		justify-content: center;
		background: rgba($color: #000, $alpha: 0.55);
	}

	&__guide {
		width: 560rpx;
		box-sizing: border-box;
		padding: 48rpx 40rpx;
		border: 1rpx solid $border-color;
		border-radius: $border-radius-base;
		background: $bg-color;
	}

	&__guide-title {
		text-align: center;
		font-size: 32rpx;
		font-weight: 500;
		color: $text-color-base;
	}

	&__guide-tip {
		margin: 16rpx 0 32rpx;
		font-size: 24rpx;
		color: $text-color-assist;
		text-align: center;
	}

	&__guide-avatar {
		display: flex;
		align-items: center;
		justify-content: center;
		width: 160rpx;
		height: 160rpx;
		margin: 0 auto 24rpx;
		padding: 0;
		border: 1rpx dashed $border-color-strong;
		border-radius: 50%;
		font-size: 22rpx;
		color: $text-color-assist;
		background: $bg-page;

		&::after {
			border: none;
		}
	}

	&__guide-avatar-img {
		width: 160rpx;
		height: 160rpx;
		border-radius: 50%;
	}

	&__guide-input {
		height: 88rpx;
		margin-bottom: 32rpx;
		padding: 0 24rpx;
		border: 1rpx solid $border-color;
		border-radius: $border-radius-base;
		text-align: center;
		color: $text-color-base;
	}

	&__guide-placeholder {
		color: $text-color-assist;
	}

	&__guide-confirm {
		width: 100%;
		border-radius: 50rem;
		background: $color-primary;
		color: $color-on-primary;
	}

	&__guide-skip {
		width: 100%;
		margin-top: 16rpx;
		font-size: 26rpx;
		color: $text-color-assist;
		background: transparent;

		&::after {
			border: none;
		}
	}
}

.login-page { min-height: 100vh; box-sizing: border-box; padding: 64rpx 40rpx; color: $text-color-base; background: $bg-page; }
.login-page__form { padding: 48rpx 40rpx; border: 1rpx solid $border-color; border-radius: $border-radius-base; background: $bg-color; }
.login-page__title { color: $text-color-base; }
.login-page__input { color: $text-color-base; border-color: $border-color-strong !important; }
.login-page__tips, .login-page__agreement { color: $text-color-assist; }
.login-page__btn--active { color: $color-on-primary; background: $color-primary; }
.login-page__wechat-btn { color: $color-on-primary; background: $color-primary !important; }
.login-page__link { color: $text-color-assist; }
.login-page__code-btn { flex: 0 0 200rpx; padding: 0; height: 88rpx; line-height: 88rpx; font-size: 26rpx; white-space: nowrap; color: $text-color-base; background: $bg-page; }
.login-page__secondary { margin-top: 20rpx; font-size: 26rpx; color: $text-color-base; background: $bg-color; border: 1rpx solid $border-color; }
.login-page__agreement { flex-wrap: wrap; padding: 24rpx 0; font-size: 24rpx; }
</style>
