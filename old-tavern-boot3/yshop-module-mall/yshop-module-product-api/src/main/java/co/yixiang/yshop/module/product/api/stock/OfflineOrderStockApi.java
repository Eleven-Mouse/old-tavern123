package co.yixiang.yshop.module.product.api.stock;

import java.math.BigDecimal;
import java.util.List;

/** 员工补交专用校验；必须在创建订单的同一数据库事务内调用。 */
public interface OfflineOrderStockApi {
    List<Snapshot> lockAndValidate(List<Selection> selections);
    void requireConsumed(List<Snapshot> snapshots);
    record Selection(Long productId, String spec, int quantity, BigDecimal expectedPrice) {}
    record Snapshot(Long productId, int beforeStock, int quantity) {}
}
