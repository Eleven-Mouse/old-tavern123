import api from './api'

/**
 * 获得banner列表 
 */
export function shopNearby(data) {
  return api.get('/store/nearby', data, { login: true })
}

/**
 * 根据桌码所属门店加载点单门店，不依赖用户定位
 */
export function shopGetById(shopId) {
  return api.get('/store/getShop', { shop_id: shopId }, { login: true })
}
/**
 * 获取首页信息
 */
export function menuGoods(data) {
  return api.get('/product/products', data, { login: true })
}

