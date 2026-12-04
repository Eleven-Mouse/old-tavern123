package co.yixiang.yshop.module.store.api.storeshop;

/** 提供给订单等模块读取的唯一店铺标识；单店模式下不存在选店流程。 */
public interface StoreShopApi {

    /**
     * 返回系统内唯一店铺 id；店铺尚未配置时抛出 ServiceException。
     */
    Long requireSingleShopId();
}
