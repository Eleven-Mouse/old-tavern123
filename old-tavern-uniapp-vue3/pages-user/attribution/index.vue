<template>
  <view class="attribution-page">
    <view class="card">
      <text class="title">确认服务员工</text>
      <text>首次绑定后，后续消费业绩将归属这位员工，不能自行更换。不绑定也可以正常点单。</text>
      <text v-if="owner?.bound">已绑定：{{ owner.employeeName }} · {{ owner.businessDate }}</text>
      <template v-else>
        <input v-model.trim="token" :disabled="busy" maxlength="20" placeholder="输入员工出示的引导码" @input="preview = null" />
        <button :disabled="busy" @tap="scan">扫描员工引导码</button>
        <button :disabled="busy" :loading="busy" @tap="check">登录并查看员工</button>
        <view v-if="preview" class="target">
          <text>服务员工：{{ preview.employeeName }}</text><text>有效至：{{ preview.expiresAt }}</text>
          <button :disabled="busy" @tap="confirmBinding">确认永久绑定</button>
        </view>
      </template>
      <text v-if="error" class="error">{{ error }}</text>
      <button :disabled="busy" @tap="continueOrder">继续点单</button>
    </view>
  </view>
</template>
<script setup>
import { ref } from 'vue'
import { onLoad, onUnload } from '@dcloudio/uni-app'
import { loginWithWechat, cancelWechatLogin } from '@/utils/member-login'
import { myAttribution, previewAttribution, bindAttribution } from '@/api/attribution'
import { useMainStore } from '@/store/store'

const main = useMainStore()
const token = ref(''), preview = ref(null), owner = ref(null), busy = ref(false), error = ref('')
let disposed = false
const parseToken = value => {
  const decoded = decodeURIComponent(value || '')
  const scene = decoded.match(/(?:^i=|[?&]token=|[?&]scene=i=)([A-Za-z0-9_-]{20})(?:$|[&#])/)
  return scene?.[1] || (/^[A-Za-z0-9_-]{20}$/.test(decoded) ? decoded : '')
}
const login = async () => {
  if (uni.getStorageSync('accessToken')) return
  // #ifdef MP-WEIXIN
  if (!uni.getStorageSync('login-agreement-accepted')) {
    uni.setStorageSync('member-login-return', `/pages-user/attribution/index?token=${encodeURIComponent(parseToken(token.value))}`)
    uni.navigateTo({ url: '/pages-user/login/login' })
    throw new Error('请先阅读协议并完成登录，再确认服务员工；也可跳过绑定继续点单。')
  }
  await loginWithWechat()
  if (disposed) throw new Error('页面已离开，请重新进入确认页面')
  return
  // #endif
  // #ifndef MP-WEIXIN
  uni.setStorageSync('member-login-return', `/pages-user/attribution/index?token=${encodeURIComponent(parseToken(token.value))}`)
  uni.navigateTo({ url: '/pages-user/login/login' })
  throw new Error('可使用手机号验证码登录；不愿提供手机号也可跳过绑定继续点单。')
  // #endif
}
const check = async () => {
  if (busy.value) return
  const selected = parseToken(token.value)
  if (!selected) { error.value = '请扫描或输入有效引导码'; return }
  busy.value = true; error.value = ''; preview.value = null
  try {
    await login()
    const identity = uni.getStorageSync('accessToken')
    const mine = await myAttribution()
    if (disposed || identity !== uni.getStorageSync('accessToken')) return
    owner.value = mine
    if (!mine.bound) {
      const data = await previewAttribution(selected)
      if (!disposed && identity === uni.getStorageSync('accessToken') && parseToken(token.value) === selected) preview.value = data
    }
  } catch (e) { if (!disposed) { if (e.code === 401 && !uni.getStorageSync('accessToken')) main.token = ''; error.value = e.msg || e.message || '引导码读取失败，请重新获取或稍后重试' } }
  finally { if (!disposed) busy.value = false }
}
const confirmBinding = async () => {
  if (busy.value || !preview.value) return
  const selected = parseToken(token.value), identity = uni.getStorageSync('accessToken')
  const { confirm } = await new Promise(resolve => uni.showModal({ title: '确认服务员工', content: `确认永久绑定${preview.value.employeeName}？后续消费业绩将归属该员工。`, success: resolve, fail: () => resolve({ confirm: false }) }))
  if (!confirm || disposed || busy.value || identity !== uni.getStorageSync('accessToken') || selected !== parseToken(token.value)) return
  busy.value = true; error.value = ''
  try { const data = await bindAttribution(selected); if (!disposed && identity === uni.getStorageSync('accessToken')) { owner.value = data; preview.value = null; token.value = '' } }
  catch (e) { if (!disposed) error.value = e.msg || e.message || '绑定未完成，请刷新核对，不能重复更换归属' }
  finally { if (!disposed) busy.value = false }
}
const scan = () => {
  if (busy.value) return
  uni.scanCode({ success: ({ result, path }) => {
    try { token.value = parseToken(path || result); preview.value = null; if (token.value) check(); else error.value = '不是有效员工引导码' }
    catch { error.value = '引导码格式无效，请重新扫描' }
  }, fail: () => { error.value = '未完成扫码，也可手动输入引导码' } })
}
const continueOrder = () => uni.switchTab({ url: '/pages/menu/menu' })
onLoad(option => {
  if (!uni.getStorageSync('privacy-notice-read')) uni.showModal({ title: '隐私提示', content: '确认绑定将记录您的会员身份与首次服务员工，用于后续消费业绩统计。无需手机号，跳过绑定也可点单。', showCancel: false, complete: () => uni.setStorageSync('privacy-notice-read', true) })
  try { token.value = parseToken(option.scene || option.token || ''); if (token.value) check() } catch { error.value = '引导码格式无效' }
})
onUnload(() => { disposed = true; cancelWechatLogin() })
</script>
<style lang="scss" scoped>
.attribution-page { min-height: 100vh; padding: 32rpx; color: $text-color-base; background: $bg-page; }
.card, .target { display: flex; flex-direction: column; gap: 24rpx; }
.card { padding: 32rpx; border: 1rpx solid $border-color; background: $bg-color; border-radius: 16rpx; }
.title { font-size: 36rpx; font-weight: bold; }
input { padding: 20rpx; border: 1rpx solid $border-color; }
.error { color: #d98670; }
</style>
