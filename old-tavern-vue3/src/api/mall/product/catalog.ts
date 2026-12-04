import request from '@/config/axios'

export const productTags = ['招牌', '新品', '高毛利', '限时特调']

export interface CatalogSku {
  id: number
  sku: string
  price: number
  cost: number
}
export interface CatalogProduct {
  id: number
  storeName: string
  shopName: string
  isShow: number
  image: string
  price: number
  cost: number
  finishedImages: string[]
  ingredientImages: string[]
  processImages: string[]
  tags: string[]
  skus: CatalogSku[]
}

export const getCatalogPage = (params: {
  pageNo: number
  pageSize: number
  storeName: string
  isShow: string
}) => request.get({ url: '/product/catalog/page', params })

export const getCatalogProduct = (id: number): Promise<CatalogProduct> =>
  request.get({ url: '/product/catalog/get', params: { id } })

export const saveProductImages = (data: Pick<CatalogProduct,
  'id' | 'image' | 'finishedImages' | 'ingredientImages' | 'processImages'>) =>
  request.put({ url: '/product/catalog/images', data })

export const saveProductTags = (data: Pick<CatalogProduct, 'id' | 'tags'>) =>
  request.put({ url: '/product/catalog/tags', data })

export const saveProductCosts = (data: { id: number; skus: { id: number; cost: number }[] }) =>
  request.put({ url: '/product/catalog/costs', data })

