package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** 堂食应收口径：商品总额扣除优惠、券和促销权益。 */
public final class DinePayableAmount {
    private DinePayableAmount() {}

    /** 先按金额列的精度确定优惠额，再计算促销权益，避免落库舍入造成抵扣不守恒。 */
    public static BigDecimal memberDiscount(BigDecimal total, BigDecimal rate) {
        return total.subtract(total.multiply(rate)).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal of(StoreOrderDO order) {
        BigDecimal amount = zero(order.getTotalPrice());
        amount = amount.subtract(zero(order.getDeductionPrice()))
                .subtract(zero(order.getCouponPrice()))
                .subtract(zero(order.getVoucherAmount()))
                .subtract(zero(order.getGiftAmount()));
        return amount.max(BigDecimal.ZERO);
    }

    private static BigDecimal zero(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
}
