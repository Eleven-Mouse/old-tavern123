import { defineStore } from 'pinia'

import cookie from '@/utils/cookie'
import { navigateTo } from '@/utils/router'
import { dineCartKey } from '@/utils/cart'

export const useMainStore = defineStore('main', {
  state: () => ({
	store: {},
	cart: [],
	orderType: 'takein',
	// 堂食扫码桌台信息（api/table.js tableScan 返回的 AppTableVO）
	tableInfo: {},
	address: {},
	addresses: {},
	member: {

	},
	openid:"",
	token:"",
	lang: 'zh-cn',
	cookieKey:'YSESSID=yshop-e4dk4o2utr3c0n95tp42p745ai',
	// 默认地为你为北京地址
	location: {},
	mycoupon: {}
  }),
  getters: {
    isLogin(state) {
      return !!(state.token || cookie.get('accessToken'))
    },
  },
  actions: {
	DEL_COUPON() {
	    	this.mycoupon = {}
	},
	SET_COUPON(coupon) {
	  	this.mycoupon = coupon
	},
	SET_ORDER_TYPE(type) {
	  	this.orderType = type
	},
	SET_TABLE_INFO(tableInfo) {
		this.tableInfo = tableInfo || {}
		if (tableInfo && tableInfo.tableId) {
			this.orderType = 'desk'
			// 持久化桌台绑定，避免冷启动后丢失导致重复扫码
			uni.setStorageSync('tableInfo', tableInfo)
		}
	},
	CLEAR_TABLE_INFO() {
		this.tableInfo = {}
		uni.removeStorageSync('tableInfo')
		if (this.orderType == 'desk') {
			this.orderType = 'takein'
		}
	},
	SET_MEMBER(member) {
		this.member = member
		cookie.set('userinfo', member)
	},
	SET_ADDRESS(address) {
		this.address = address
	},
	SET_ADDRESSES(addresses) {
		this.addresses = addresses
	},
	SET_STORE(store) {
		this.store = store
	},
	SET_CART(cart) {
		this.cart = cart
	},
	REMOVE_CART(state) {
		this.cart = []
	},
	setCookie(state, provider) {
		state.cookie = provider;
		uni.setStorage({
			key: 'cookieKey',
			data: provider
		});
	},
	SET_LOCATION(location) {
		this.location = location;
	},
	SET_OPENID(openid) {
		this.openid = openid;
	},
	SET_TOKEN(token) {
		this.token = token;
		cookie.set('accessToken', token)
	},
	  
    setAccessToken(user) {
      cookie.set('accessToken', user)
      // return getUserInfo()
    },
    setSelectAddress(id) {
      const list = Array.isArray(this.addresses) ? this.addresses : []
      this.address = list.find(item => item.id == id) || {}
    },
    init() {
      const accessToken = cookie.get('accessToken')
      const userinfo = cookie.get('userinfo')
      if (accessToken) {
        this.token = accessToken
      }
      if (userinfo && typeof userinfo === 'object') {
        this.member = userinfo
      }
      // 恢复持久化的桌台绑定（冷启动场景）
      const tableInfo = uni.getStorageSync('tableInfo')
      if (tableInfo && tableInfo.tableId) {
        this.tableInfo = tableInfo
        this.orderType = 'desk'
      }
    },
    logout() {
      const key = dineCartKey(this)
      if (key) uni.removeStorageSync(key)
      this.member = {}
      this.cart = []
      this.token = ''
      cookie.remove('accessToken')
      cookie.remove('userinfo')
      navigateTo('/pages-user/login/login')
    },
  },
})
