import request from '@/config/axios'

// 一级分类包含其二级分类商品，二级分类仅查询自身。
export const getCategoryProductPage = (params: any) =>
  request.get({ url: '/product/catalog/category-page', params })
