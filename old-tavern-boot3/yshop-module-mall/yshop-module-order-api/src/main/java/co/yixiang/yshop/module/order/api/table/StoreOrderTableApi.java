package co.yixiang.yshop.module.order.api.table;

/**
 * 订单桌台信息 API 接口
 *
 * 供桌台模块（store）在换桌/并桌/分桌时迁移订单桌号快照，避免 store-biz 反向依赖 order-biz
 *
 * @author yshop
 */
public interface StoreOrderTableApi {

    /**
     * 更新订单的桌台信息（换桌/并桌/分桌时调用）
     *
     * @param orderId   订单id（yshop_store_order 主键）
     * @param tableId   新桌台id
     * @param tableCode 新桌号快照
     */
    void updateTableInfo(Long orderId, Long tableId, String tableCode);

}
