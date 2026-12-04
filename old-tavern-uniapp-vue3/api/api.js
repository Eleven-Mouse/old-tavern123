// #ifdef H5
// h5端
import Fly from 'flyio/dist/npm/fly'
// #endif

// #ifdef APP-PLUS
// app端
import Fly from 'flyio/dist/npm/wx'
// #endif

// #ifdef MP-WEIXIN
import Fly from 'flyio/dist/npm/wx'
// #endif

import { handleLoginFailure } from '@/utils'
import { isWeixin } from '@/utils/util'
import { VUE_APP_API_URL } from '@/config'
import cookie from '@/utils/cookie'
import { switchTab } from '@/utils/router'
import { logger } from '@/utils/logger'
import { useMainStore } from '@/store/store'
import { dineCartKey } from '@/utils/cart'
import { beginOrderTiming } from '@/utils/order-timing'

const fly = new Fly()
fly.config.baseURL = VUE_APP_API_URL

fly.interceptors.response.use(
  response => {
    // 定时刷新access-token
    return response
  },
  error => {
    if (error.status == 401) {
      handleLoginFailure()
      return Promise.reject({ msg: '未登录', toLogin: true })
    }
    const errData = error.response && error.response.data
    if (errData && errData.status == 5109) {
      uni.showToast({
        title: errData.msg,
        icon: 'none',
        duration: 2000,
      })
    }
    return Promise.reject(error)
  }
)

const defaultOpt = { login: true }

function baseRequest(options) {
  const timing = beginOrderTiming(options.url)
  if (timing) options.headers = { ...options.headers, 'X-Order-Timing-Id': timing.traceId }
  const token = cookie.get('accessToken')
  logger.debug('[api] request token present:', !!token)

  options.headers = {
    ...options.headers,
  }

  // 尊重 login 选项；有 token 时才附带 Authorization，避免空 Bearer
  if (options.login !== false && token) {
    options.headers = {
      ...options.headers,
      Authorization: 'Bearer ' + token,
    }
  }

  // 结构请求需要的参数
  const { url, params, data, login, ...option } = options
  const payload = params || data || {}
  const requestTable = payload.tableId != null
    ? { tableId: payload.tableId, sessionToken: payload.tableSessionToken }
    : { ...useMainStore().tableInfo }

  // 发起请求
  return fly
    .request(url, params || data, {
      ...option,
    })
    .then(res => {
     
      const data = res.data || {}
	 // #ifdef H5
	 if (res.data.code == 1004004002) {
		 if(isWeixin()){
			const url = cookie.get('index_url')
			logger.debug('[api] redirect_uri:', url)
			location.href = url
			return
		}
      }
	  // #endif
	  
      if (res.status !== 200) {
        return Promise.reject({ msg: '请求失败', res, data })
      }

    
      if (data.code == 401) {
        uni.hideLoading()
        handleLoginFailure()
        uni.showToast({
          title: data.msg,
          icon: 'none',
          duration: 2000,
        })
        return Promise.reject({ msg: data.msg, res, data })
      }

      if (data.code != 0) {
        // 1008016102 桌码解析无效；1008016108 桌台会话失效（含结账清台后令牌过期）——统一退出桌台模式。
        if (data.code == 1008016102 || data.code == 1008016108) {
          const main = useMainStore()
          // 原桌请求可能在重新扫码后才返回，不能清掉目标桌的新会话或购物车。
          if (String(main.tableInfo?.tableId) !== String(requestTable.tableId)
            || main.tableInfo?.sessionToken !== requestTable.sessionToken) {
            return Promise.reject({ data, res })
          }
          const key = dineCartKey(main)
          if (key) uni.removeStorageSync(key)
          main.CLEAR_TABLE_INFO()
          main.REMOVE_CART()
          uni.showToast({
            title: '桌台会话已失效，请重新扫描桌码',
            icon: 'none',
            duration: 2000,
          })
          switchTab('/pages/menu/menu')
          return Promise.reject({ data, res })
        }
        uni.showToast({
          title: data.msg,
          icon: 'none',
          duration: 2000,
        })
        return Promise.reject({ data, res })
      }


      timing?.finish(true, data.data)
      return Promise.resolve(data.data, res)
    })
    .catch(error => { timing?.finish(false); throw error })
}

/**
 * http 请求基础类
 * 参考文档 https://www.kancloud.cn/yunye/axios/234845
 *
 */
const request = ['post', 'put', 'patch'].reduce((request, method) => {
  /**
   *
   * @param url string 接口地址
   * @param data object get参数
   * @param options object axios 配置项
   * @returns {AxiosPromise}
   */
  request[method] = (url, data = {}, options = {}) => {
    logger.debug('[api]', method.toUpperCase(), url)
    return baseRequest(Object.assign({ url, data, method }, defaultOpt, options))
  }
  return request
}, {})

;['get', 'delete', 'head'].forEach(method => {
  /**
   *
   * @param url string 接口地址
   * @param params object get参数
   * @param options object axios 配置项
   * @returns {AxiosPromise}
   */
  request[method] = (url, params = {}, options = {}) => {
    return baseRequest(Object.assign({ url, params, method }, defaultOpt, options))
  }
})

export default request
