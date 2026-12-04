import request from '@/config/axios'
export interface Preparation {
  productId: number
  ingredients: string
  ingredientImages: string[]
  processImages: string[]
  steps: string
}
export const getPreparation = (id: number) =>
  request.get<Preparation>({ url: `/product/preparation/${id}` })
export const savePreparation = (data: Preparation) =>
  request.put({ url: '/product/preparation', data })
