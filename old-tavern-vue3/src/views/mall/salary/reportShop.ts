import { getShopList, type ShopVO } from '@/api/mall/store/shop'
import { useUserStore } from '@/store/modules/user'

type ShopScope = { shopId: number; error?: never } | { shopId?: never; error: string }

export const resolveReportShop = async (): Promise<ShopScope> => {
  const user = useUserStore()
  const shopId = (user.getUser as { shopId?: number }).shopId
  if (shopId != null && Number.isSafeInteger(shopId) && shopId > 0) return { shopId }
  if (!user.getPermissions.some(permission => ['*:*:*', 'store:shop:query'].includes(permission))) {
    return { error: '当前账号未关联本店，请联系管理员配置账号所属店铺。' }
  }
  try {
    const shops: ShopVO[] = await getShopList()
    if (shops.length !== 1 || !Number.isSafeInteger(shops[0].id) || shops[0].id <= 0) {
      return { error: '无法唯一确定本店，请管理员核对单店配置后重试。' }
    }
    return { shopId: shops[0].id }
  } catch {
    return { error: '本店信息读取失败，请检查权限或网络后重新查询。' }
  }
}
