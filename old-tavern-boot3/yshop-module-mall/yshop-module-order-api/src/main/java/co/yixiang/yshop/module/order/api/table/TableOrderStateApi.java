package co.yixiang.yshop.module.order.api.table;

import java.util.List;

/** 桌台有效订单查询，避免门店模块依赖订单实现。 */
public interface TableOrderStateApi {
    List<OrderState> activeOrders(Long tableId);
    void bindSession(Long tableId, Long sessionId);
    record OrderState(Long id, Integer state) {}
}
