import stringify from '@/utils/querystring'

import router from './router'
import cookie from './cookie'
import { useMainStore } from '@/store/store'

export const handleLoginFailure = () => {
  const main = useMainStore()
  main.SET_TOKEN('')
  main.SET_MEMBER({})
  main.SET_OPENID('')
  const pages = getCurrentPages()
  const page = pages[pages.length - 1]
  if (page?.route && page.route !== 'pages-user/login/login') {
    const query = Object.entries(page.options || {}).map(([key, value]) => `${encodeURIComponent(key)}=${encodeURIComponent(value)}`).join('&')
    uni.setStorageSync('member-login-return', `/${page.route}${query ? '?' + query : ''}`)
  }
  uni.redirectTo({
    url: '/pages-user/login/login',
  })
}

export function parseUrl(location) {
  if (typeof location === 'string') return location
  const { url, query } = location

  const queryStr = stringify(query)

  if (!queryStr) {
    return url
  }

  return `${url}?${queryStr}`
}

const toAuth = () => {
  uni.showToast({
    title: '暂未开放',
    icon: 'none',
    duration: 2000,
  })
}

export default {
  install: (app, options) => {
    // 在这里编写插件代码
    // 注入一个全局可用的 $translate() 方法
    app.config.globalProperties.$yrouter = router
    app.config.globalProperties.$cookie = cookie
    app.config.globalProperties.$toAuth = toAuth
    app.config.globalProperties.$onClickLeft = () => {
      router.back()
	  //uni.navigateBack()
	  //const mypage = getCurrentPages()
	  //console.log('mypage:',mypage)
    }

    // #ifdef H5
    app.config.globalProperties.$platform = 'h5'
    // #endif

    // #ifdef APP-PLUS
    // app端
    app.config.globalProperties.$platform = 'app'
    // #endif

    // #ifdef MP-WEIXIN
    app.config.globalProperties.$platform = 'routine'
    // #endif
  },
}
