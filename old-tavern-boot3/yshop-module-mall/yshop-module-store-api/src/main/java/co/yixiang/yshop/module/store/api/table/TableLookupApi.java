package co.yixiang.yshop.module.store.api.table;

/** 提供桌台归属查询，避免订单模块依赖门店模块的业务实现。 */
public interface TableLookupApi {
    Long getShopId(Long tableId);
}
