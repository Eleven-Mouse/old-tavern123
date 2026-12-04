package co.yixiang.yshop.module.order.service.storeorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoreOrderServiceImplTest {

    @Test
    void validateRefundAmount_shouldRejectNonPositiveAmount() {
        assertThrows(ServiceException.class, () -> StoreOrderServiceImpl.validateRefundAmount(BigDecimal.ZERO));
        assertThrows(ServiceException.class, () -> StoreOrderServiceImpl.validateRefundAmount(new BigDecimal("-0.01")));
        assertDoesNotThrow(() -> StoreOrderServiceImpl.validateRefundAmount(new BigDecimal("0.01")));
    }

    @Test
    void isInCurrentShopScope_shouldOnlyAllowCurrentShopOrPlatformAccount() {
        assertTrue(StoreOrderServiceImpl.isInCurrentShopScope(10L, 10L));
        assertTrue(StoreOrderServiceImpl.isInCurrentShopScope(0L, 11L));
        assertFalse(StoreOrderServiceImpl.isInCurrentShopScope(10L, 11L));
    }
}
