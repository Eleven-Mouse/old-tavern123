package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;

public final class DineSettlementGuard {
    private DineSettlementGuard() {}

    public static boolean grouped(StoreOrderDO order) {
        String type = order.getPayType();
        return "table_checkout_offline".equals(type) || type != null && type.startsWith("online_pending_table_");
    }

    public static boolean locked(StoreOrderDO order) {
        return grouped(order) || order.getPayType() != null && order.getPayType().startsWith("online_pending_");
    }

    public static void requireSingle(StoreOrderDO order) {
        if (grouped(order)) throw new ServiceException(409, "本桌正在整桌结账，请从本桌账单操作");
    }
}
