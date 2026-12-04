package co.yixiang.yshop.module.order.service.dineorder;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DineMemberDiscountTest {
    @Test
    void halfCent_shouldRoundDiscountBeforeDeterminingRemainingPayable() {
        BigDecimal total = new BigDecimal("100.05");
        BigDecimal discount = DinePayableAmount.memberDiscount(total, new BigDecimal("0.90"));
        assertEquals(new BigDecimal("10.01"), discount);
        assertEquals(new BigDecimal("90.04"), total.subtract(discount));
    }

    @Test
    void exactCentAndNoDiscount_shouldKeepExistingAmounts() {
        assertEquals(new BigDecimal("10.00"), DinePayableAmount.memberDiscount(new BigDecimal("100.00"), new BigDecimal("0.90")));
        assertEquals(new BigDecimal("0.00"), DinePayableAmount.memberDiscount(new BigDecimal("100.00"), BigDecimal.ONE));
    }
}
