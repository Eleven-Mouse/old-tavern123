<template>
	<uv-navbar
	  :fixed="false"
	  :title="title"
	  left-arrow
	  @leftClick="$onClickLeft"
	/>
	<view class="userinfo-page d-flex flex-column">
		<view class="flex-fill userinfo-page__form">
            <list-cell :hover="false"><view>会员编号：{{ member.memberCode || '暂未生成' }}</view></list-cell>
			<list-cell :hover="false">
				<view class="userinfo-page__field w-100 d-flex align-items-center">
					<view class="userinfo-page__label">头像</view>
					<view class="userinfo-page__input flex-fill">
						<view class="userinfo-page__field userinfo-page__field--relative w-100 d-flex align-items-center">
							<view class="userinfo-page__avatar-row d-flex align-items-center">
								<view class="mr-1">
									<uv-avatar :src="isImageUrl(member.avatar) ? resolveImageUrl(member.avatar) : ''" size="60"></uv-avatar>
								</view>
								<view class="flex-1 userinfo-page__change-avatar">
                                    <!-- #ifdef MP-WEIXIN -->
                                    <button size="mini" open-type="chooseAvatar" @chooseavatar="chooseavatar" :disabled="uploading" type="success">选择头像</button>
                                    <!-- #endif -->
                                    <!-- #ifndef MP-WEIXIN -->
                                    <button size="mini" @tap="chooseImage" :disabled="uploading">选择头像</button>
                                    <!-- #endif -->
								</view>
							</view>
						</view>
					</view>
				</view>
				
			</list-cell>
			<list-cell :hover="false">
				<view class="userinfo-page__field w-100 d-flex align-items-center">
					<view class="userinfo-page__label">昵称</view>
					<view class="userinfo-page__input flex-fill">
						<input type="nickname" placeholder="请填写昵称" placeholder-class="text-color-assist font-size-base" 
						v-model="member.nickname" @change="member.nickname = $event.detail.value" @blur="member.nickname = $event.detail.value">
					</view>
				</view>
			</list-cell>
			<list-cell :hover="false">
				<view class="userinfo-page__field userinfo-page__field--relative w-100 d-flex align-items-center">
					<view class="userinfo-page__label">手机号码</view>
					<view class="userinfo-page__input flex-fill">
						<input type="text" v-model="member.mobile" placeholder="未绑定，不影响点单或使用权益" disabled>
                        <button v-if="!member.mobile" size="mini" @tap="bindingVisible = !bindingVisible">绑定手机号</button>
                        <view v-if="bindingVisible">
                            <input v-model="bindingMobile" type="number" maxlength="11" placeholder="手机号" />
                            <input v-model="bindingCode" type="number" maxlength="6" placeholder="短信验证码" />
                            <button size="mini" :disabled="bindingBusy || seconds > 0" @tap="sendBindingCode">{{ seconds > 0 ? seconds + '秒后重试' : '主动发送验证码' }}</button>
                            <button size="mini" :disabled="bindingBusy" @tap="submitBinding">验证并绑定</button>
                            <text>手机号已属于其他会员时不会自动合并，可使用短信登录原会员。</text>
                        </view>
					</view>
				</view>
			</list-cell>
			<list-cell :hover="false">
				<view class="userinfo-page__field w-100 d-flex align-items-center">
					<view class="userinfo-page__label">性别</view>
					<view class="userinfo-page__input flex-fill">
						<view class="userinfo-page__radio-group">
							<view
								class="userinfo-page__radio"
								:class="{ 'userinfo-page__radio--checked': member.gender == '0' }"
								@tap="member.gender=0"
							>先生</view>
							<view
								class="userinfo-page__radio"
								:class="{ 'userinfo-page__radio--checked': member.gender == '1' }"
								@tap="member.gender=1"
							>女士</view>
						</view>
					</view>
				</view>
			</list-cell>
			<list-cell :hover="false" :arrow="!member.birthday">
				<view class="userinfo-page__field w-100 d-flex align-items-center">
					<view class="userinfo-page__label">生日</view>
					<view class="userinfo-page__input flex-fill">
						<picker mode="date" :value="member.birthday" :start="startDate" :end="endDate" @change="handleDateChange">
							{{member.birthday ? member.birthday : '点击填写'}}
						</picker>
					</view>
				</view>
			</list-cell>
			<list-cell :hover="false" last>
				<view class="userinfo-page__field w-100 d-flex align-items-center">
					<view class="userinfo-page__label">加入时间</view>
					<view class="userinfo-page__input flex-fill">
						<text>{{ joinedTime }}</text>
					</view>
				</view>
			</list-cell>
		</view>
		<view class="userinfo-page__actions d-flex flex-column align-items-center just-content-center">
			<button type="primary" class="userinfo-page__save-btn" :disabled="saving || uploading || bindingBusy" :loading="saving" @tap="save">保存</button>
			<button class="userinfo-page__logout-btn" @tap="handleLogout">退出登录</button>
		</view>

	</view>
</template>

<script setup>
import { ref, computed } from 'vue'
import { useMainStore } from '@/store/store'
import { onLoad, onUnload } from '@dcloudio/uni-app'
import { formatDateTime } from '@/utils/util'
import { updateMemberProfile, userGetUserInfo, bindMemberMobile } from '@/api/user'
import { smsSend } from '@/api/auth'
import { VUE_APP_UPLOAD_URL } from '@/config'
import { isImageUrl, resolveImageUrl } from '@/utils/image'

const main = useMainStore()
const title = ref('用户设置')
const member = ref({}), saving = ref(false), uploading = ref(false)
const bindingVisible = ref(false), bindingMobile = ref(''), bindingCode = ref(''), bindingBusy = ref(false), seconds = ref(0)
let original = {}, timer = null, disposed = false
const message = error => error?.msg || error?.data?.msg || error?.message || '操作未完成，请重试'
const currentIdentity = id => !disposed && main.member?.id === id
const resetProfile = value => { original = { ...value }; member.value = { ...value } }
onLoad(() => resetProfile(main.member))
onUnload(() => { disposed = true; if (timer) clearInterval(timer) })
const joinedTime = computed(() => member.value.createTime == null ? '' : formatDateTime(member.value.createTime))
const startDate = '1900-01-01'
const endDate = new Date().getFullYear() + '-' + String(new Date().getMonth() + 1).padStart(2, '0') + '-' + String(new Date().getDate()).padStart(2, '0')
const handleDateChange = event => { member.value.birthday = event.detail.value }
const uploadAvatar = filePath => {
  if (uploading.value || !filePath) return
  const id = main.member?.id
  uploading.value = true
  uni.uploadFile({
    url: VUE_APP_UPLOAD_URL, filePath, name: 'file',
    header: { Authorization: 'Bearer ' + (main.token || uni.getStorageSync('accessToken')) },
    success: response => {
      if (!currentIdentity(id)) return
      try {
        const result = JSON.parse(response.data)
        if (response.statusCode !== 200 || result.code !== 0 || typeof result.data !== 'string') throw new Error('头像上传失败')
        member.value.avatar = result.data
      } catch (error) { uni.showToast({ title: message(error), icon: 'none' }) }
    },
    fail: () => { if (currentIdentity(id)) uni.showToast({ title: '头像上传失败，请重试', icon: 'none' }) },
    complete: () => { uploading.value = false }
  })
}
const chooseavatar = event => uploadAvatar(event.detail.avatarUrl)
const chooseImage = () => uni.chooseImage({ count: 1, success: result => uploadAvatar(result.tempFilePaths?.[0]) })
const refreshProfile = async id => {
  const value = await userGetUserInfo()
  if (!currentIdentity(id)) return
  main.SET_MEMBER(value); resetProfile(value)
}
const save = async () => {
  if (saving.value || uploading.value || bindingBusy.value) return
  const id = main.member?.id, data = {}
  for (const key of ['nickname', 'birthday', 'gender', 'avatar']) {
    if (member.value[key] !== original[key] && member.value[key] !== '' && member.value[key] != null) data[key] = member.value[key]
  }
  saving.value = true
  try {
    await updateMemberProfile(data)
    await refreshProfile(id)
    if (currentIdentity(id)) uni.showToast({ title: '资料已保存', icon: 'success' })
  } catch (error) { if (currentIdentity(id)) uni.showToast({ title: message(error), icon: 'none' }) }
  finally { saving.value = false }
}
const sendBindingCode = async () => {
  if (bindingBusy.value || seconds.value > 0) return
  if (!/^1[3-9]\d{9}$/.test(bindingMobile.value)) { uni.showToast({ title: '请输入正确手机号', icon: 'none' }); return }
  bindingBusy.value = true
  try {
    await smsSend({ mobile: bindingMobile.value, scene: 2 })
    if (disposed) return
    seconds.value = 60
    timer = setInterval(() => { if (--seconds.value <= 0) { clearInterval(timer); timer = null } }, 1000)
    uni.showToast({ title: '已提交发送请求', icon: 'none' })
  } catch (error) { if (!disposed) uni.showToast({ title: message(error), icon: 'none' }) }
  finally { bindingBusy.value = false }
}
const submitBinding = async () => {
  if (bindingBusy.value) return
  const id = main.member?.id
  bindingBusy.value = true
  try {
    await bindMemberMobile({ mobile: bindingMobile.value, code: bindingCode.value })
    await refreshProfile(id)
    if (currentIdentity(id)) { bindingVisible.value = false; bindingCode.value = ''; uni.showToast({ title: '绑定成功', icon: 'success' }) }
  } catch (error) { if (currentIdentity(id)) uni.showToast({ title: message(error), icon: 'none' }) }
  finally { bindingBusy.value = false }
}
// 退出登录：清除登录态并回登录页；保留桌台绑定 tableInfo，不中断当前桌码流程
const handleLogout = () => {
  uni.showModal({
    title: '退出登录',
    content: '确定要退出当前账号吗？',
    success: ({ confirm }) => {
      if (!confirm) return
      uni.removeStorageSync('userinfo')
      uni.removeStorageSync('accessToken')
      main.SET_MEMBER({})
      main.SET_TOKEN('')
      uni.reLaunch({ url: '/pages-user/login/login' })
    }
  })
}
</script>

<style lang="scss" scoped>
// 用户设置页局部 token（与 uni.scss 全局变量配合）
$userinfo-padding-y: 20rpx;
$userinfo-padding-x: $spacing-row-lg;
$userinfo-form-radius: 8rpx;
$userinfo-label-width: 160rpx;
$userinfo-radio-gap: 10rpx;
$userinfo-radio-padding-y: 10rpx;
$userinfo-radio-padding-x: 30rpx;
$userinfo-radio-border-width: 2rpx;
$userinfo-avatar-btn-height: 60rpx;
$userinfo-save-btn-width: 90%;
$userinfo-save-btn-radius: 50rem;
$userinfo-logout-btn-width: 90%;
$userinfo-logout-btn-radius: 50rem;

page {
	height: 100%;
}

.userinfo-page {
	--userinfo-padding-y: #{$userinfo-padding-y};
	--userinfo-padding-x: #{$userinfo-padding-x};
	--userinfo-label-width: #{$userinfo-label-width};
	--userinfo-radio-gap: #{$userinfo-radio-gap};
	--userinfo-avatar-btn-height: #{$userinfo-avatar-btn-height};
	--userinfo-save-btn-width: #{$userinfo-save-btn-width};
	--userinfo-logout-btn-width: #{$userinfo-logout-btn-width};

	padding: var(--userinfo-padding-y) var(--userinfo-padding-x);

	&__form {
		border-radius: $userinfo-form-radius;
	}

	&__field {
		&--relative {
			position: relative;
		}
	}

	&__label {
		width: var(--userinfo-label-width);
		font-size: $font-size-base;
		color: $text-color-base;
	}

	&__radio-group {
		display: flex;
		justify-content: flex-start;
		gap: var(--userinfo-radio-gap);
	}

	&__radio {
		padding: $userinfo-radio-padding-y $userinfo-radio-padding-x;
		border-radius: $border-radius-base;
		border: $userinfo-radio-border-width solid $text-color-assist;
		color: $text-color-assist;
		font-size: $font-size-base;

		&--checked {
			background-color: $color-primary;
			color: $color-on-primary;
			border-color: $color-primary;
		}
	}

	&__actions {
		height: calc((100vh - var(--userinfo-padding-y) * 2) / 2);
	}

	&__save-btn {
		width: var(--userinfo-save-btn-width);
		border-radius: $userinfo-save-btn-radius !important;
		font-size: $font-size-lg;
	}

	&__logout-btn {
		width: var(--userinfo-logout-btn-width);
		margin-top: var(--userinfo-padding-y);
		border-radius: $userinfo-logout-btn-radius !important;
		font-size: $font-size-lg;
		background-color: $color-error-bg;
		color: $color-error;
	}

	&__change-avatar {
		right: 0;
		height: var(--userinfo-avatar-btn-height);

		button {
			background-color: $color-primary;
			color: $color-on-primary;
		}
	}
}

.userinfo-page { min-height: 100vh; color: $text-color-base; background: $bg-page; }
</style>
