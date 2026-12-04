package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineCheckoutReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorder.AppStoreOrderServiceImpl;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DineTableCheckoutCompatibilityTest {
    @Test
    void originalCallbackRoutesTableSettlementAndLeavesLegacyOrderLookupUntouched() {
        var app = new AppStoreOrderServiceImpl();
        var checkout = mock(DineTableCheckoutService.class);
        var orders = mock(StoreOrderMapper.class);
        ReflectionTestUtils.setField(app, "tableCheckout", checkout);
        ReflectionTestUtils.setField(app, "storeOrderMapper", orders);
        app.paySuccess("TB123", "weixin", BigDecimal.TEN);
        verify(checkout).confirmOnline("TB123", "weixin", BigDecimal.TEN);
        verifyNoInteractions(orders);
    }

    @Test
    void singleOrderEntryCannotRetryOrSwitchAGroupedPayment() {
        var orders = mock(StoreOrderMapper.class);
        when(orders.selectOne(any(LambdaQueryWrapper.class))).thenReturn(StoreOrderDO.builder()
                .id(10L).orderId("D10").tableId(5L).orderState(60).paid(0).payType("online_pending_table_weixin").build());
        var checkout = new DineCheckoutService(mock(TableRuntimeApi.class), orders, null, null, null, null, null, null);
        var req = new DineCheckoutReqVO(); req.setOrderId("D10"); req.setTableId(5L); req.setTableSessionToken("valid");
        assertThrows(ServiceException.class, () -> checkout.previewAmount(req));
        assertThrows(ServiceException.class, () -> checkout.requestOffline(req));
        assertThrows(ServiceException.class, () -> checkout.reconcile(req, true));
        verify(orders, never()).update(any(), any());
    }
}
