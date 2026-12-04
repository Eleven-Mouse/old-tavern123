<script setup>
import { onHide,onLaunch,onShow } from '@dcloudio/uni-app'
import { useMainStore } from '@/store/store'
const main = useMainStore()
import { loginWithWechat } from '@/utils/member-login'
import { DEV_CONFIG } from '@/config'
let automaticLoginAttempted = false

onLaunch(() => {
	console.log('App Launch')
	// 冷启动从本地恢复会话，避免 Pinia 空态导致登录态丢失
	main.init()
	// #ifdef MP-WEIXIN
	// 冷启动静默登录一次；已有 token 则跳过；开发期 skipLogin 时完全跳过
	if (!main.isLogin && !DEV_CONFIG.skipLogin && uni.getStorageSync('login-agreement-accepted')) {
		wechatMiniLogin()
	}
	// #endif
})

onShow(() => {
    console.log('App Show')
})

onHide(() => {
   console.log('App Hide')
})



const wechatMiniLogin = () => {
	if (automaticLoginAttempted) return
	automaticLoginAttempted = true
	loginWithWechat().catch(() => {
		// 自动登录失败后由登录页提供重试与自愿短信入口。
	})
}

</script>

<style lang="scss">
@import '~@/static/style/app.scss';
</style>
