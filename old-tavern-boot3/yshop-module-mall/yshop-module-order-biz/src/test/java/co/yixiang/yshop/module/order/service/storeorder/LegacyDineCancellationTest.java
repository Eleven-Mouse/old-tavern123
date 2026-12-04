package co.yixiang.yshop.module.order.service.storeorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.order.vo.AppStoreOrderQueryVo;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeordercartinfo.StoreOrderCartInfoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LegacyDineCancellationTest {
    @Spy @InjectMocks private AppStoreOrderServiceImpl service;
    @Mock private StoreOrderMapper storeOrderMapper;
    @Mock private StoreOrderCartInfoService storeOrderCartInfoService;

    @Test
    void legacyCancel_shouldRejectDineOrderBeforeStockCouponOrDeletion() {
        var order = new AppStoreOrderQueryVo();
        order.setId(1L); order.setDineType(1); order.setPaid(0);
        doReturn(order).when(service).getOrderInfo("D1", 7L);
        assertThrows(ServiceException.class, () -> service.cancelOrder("D1", 7L));
        verifyNoInteractions(storeOrderMapper);
    }

    @Test
    void delayedCancellation_shouldAlsoRejectDineOrder() {
        var order = new AppStoreOrderQueryVo();
        order.setId(1L); order.setDineType(1); order.setPaid(0);
        doReturn(order).when(service).getOrderInfo("D1", null);
        assertThrows(ServiceException.class, () -> service.cancelOrder("D1", null));
        verifyNoInteractions(storeOrderMapper);
    }

    @Test
    void nonDineOrder_shouldKeepLegacyCancellationPath() {
        var order = new AppStoreOrderQueryVo();
        order.setId(1L); order.setDineType(0); order.setPaid(0); order.setStatus(0); order.setCouponId(0);
        doReturn(order).when(service).getOrderInfo("M1", 7L);
        when(storeOrderCartInfoService.list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(java.util.List.of());
        service.cancelOrder("M1", 7L);
        verify(storeOrderMapper).deleteById(1L);
    }
}
