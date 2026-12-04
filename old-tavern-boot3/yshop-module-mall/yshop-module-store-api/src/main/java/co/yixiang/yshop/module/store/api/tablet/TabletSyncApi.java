package co.yixiang.yshop.module.store.api.tablet;

/** 通知指定门店的出品屏刷新快照。 */
public interface TabletSyncApi {
    void refresh(Long shopId);

    default void refreshWithTiming(Long shopId, OrderTimingTrace timing) {
        refresh(shopId);
    }

    /** 提交后推送单笔订单增量；旧客户端仍由实现端发送刷新兜底。 */
    default void syncOrder(Long shopId, java.util.Map<String, Object> order, OrderTimingTrace timing) {
        refreshWithTiming(shopId, timing);
    }
}
