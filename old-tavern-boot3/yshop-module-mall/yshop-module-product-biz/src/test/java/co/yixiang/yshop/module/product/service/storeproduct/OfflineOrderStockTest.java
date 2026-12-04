package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.product.api.stock.OfflineOrderStockApi.*;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfflineOrderStockTest {
    final OfflineOrderStockMapper mapper = mock(OfflineOrderStockMapper.class);
    final OfflineOrderStockService service = new OfflineOrderStockService(mapper);
    @Test void quantityAggregatesAcrossSpecsAndNotesBeforeCheckingStock() {
        when(mapper.lockStock(1L)).thenReturn(3);
        assertThrows(ServiceException.class, () -> service.lockAndValidate(List.of(
                new Selection(1L, "小杯", 2, BigDecimal.TEN), new Selection(1L, "大杯", 2, BigDecimal.TEN))));
        verify(mapper, never()).lockPrice(anyLong(), anyString());
    }
    @Test void productsLockInIdOrderAndRequireOriginalSkuPrice() {
        when(mapper.lockStock(anyLong())).thenReturn(10);
        when(mapper.lockPrice(1L, "小杯,正常")).thenReturn(BigDecimal.TEN);
        when(mapper.lockPrice(2L, "标准")).thenReturn(BigDecimal.ZERO);
        var snapshots = service.lockAndValidate(List.of(new Selection(2L, "标准", 1, BigDecimal.ZERO),
                new Selection(1L, "小杯|正常", 2, BigDecimal.TEN)));
        var order = inOrder(mapper); order.verify(mapper).lockStock(1L); order.verify(mapper).lockStock(2L);
        assertEquals(2, snapshots.size()); assertEquals(2, snapshots.get(0).quantity());
    }
    @Test void invalidProductSkuOrPriceStopsReplay() {
        var selection = List.of(new Selection(1L, "小杯", 1, BigDecimal.TEN));
        assertThrows(ServiceException.class, () -> service.lockAndValidate(selection));
        when(mapper.lockStock(1L)).thenReturn(5);
        assertThrows(ServiceException.class, () -> service.lockAndValidate(selection));
        when(mapper.lockPrice(1L, "小杯")).thenReturn(BigDecimal.ONE);
        assertThrows(ServiceException.class, () -> service.lockAndValidate(selection));
    }
    @Test void detectsLegacyStockLockSkipInsteadOfCommittingOrderWithoutStockDeduction() {
        when(mapper.currentStock(1L)).thenReturn(10);
        assertEquals(503, assertThrows(ServiceException.class, () -> service.requireConsumed(List.of(new Snapshot(1L, 10, 2)))).getCode());
        when(mapper.currentStock(1L)).thenReturn(8);
        assertDoesNotThrow(() -> service.requireConsumed(List.of(new Snapshot(1L, 10, 2))));
    }
}
