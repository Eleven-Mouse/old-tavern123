package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineCheckoutReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.egzosn.pay.spring.boot.core.PayServiceManager;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DineOnlinePaymentTest {
    @Mock private StoreOrderMapper orders;
    @Mock private co.yixiang.yshop.module.store.api.table.TableRuntimeApi tables;
    @Mock private PayServiceManager payments;
    @Mock private StoreOrderStatusService logs;
    @Mock private OperationReminderApi reminders;
    @Mock private DinePaymentGateway gateway;
    @Mock private ConsumptionLotteryReceiptService lotteryReceipts;
    @InjectMocks private DineOrderServiceImpl service;
    @InjectMocks private DineCheckoutService checkout;

    @Test
    void missingPaymentChannel_shouldNotFreezeOrder() {
        DineCheckoutReqVO req = new DineCheckoutReqVO();
        req.setOrderId("D1");
        req.setTableId(1L);
        req.setTableSessionToken("table-session");
        req.setPayType("weixin");
        req.setPlatform("mini");

        assertThrows(ServiceException.class, () -> checkout.startOnline(req));
        verifyNoInteractions(orders);
    }

    @Test
    void payable_shouldDeductAllDiscountsAndNotBecomeNegative() {
        StoreOrderDO order = StoreOrderDO.builder().totalPrice(new BigDecimal("50.00"))
                .deductionPrice(new BigDecimal("5.00")).couponPrice(new BigDecimal("3.00"))
                .voucherAmount(new BigDecimal("4.00")).giftAmount(new BigDecimal("2.00")).build();
        assertEquals(new BigDecimal("36.00"), DinePayableAmount.of(order));
        order.setGiftAmount(new BigDecimal("100.00"));
        assertEquals(BigDecimal.ZERO, DinePayableAmount.of(order));
    }

    @Test
    void callbackAmountDiffersFromFrozenPayable_shouldNotSettleOrder() {
        StoreOrderDO order = StoreOrderDO.builder().id(1L).orderId("D1").dineType(1)
                .orderState(60).stateVersion(1).paid(0).payType("online_pending_weixin")
                .payableAmount(new BigDecimal("28.00")).build();
        when(orders.selectOne(any(LambdaQueryWrapper.class))).thenReturn(order);

        assertThrows(ServiceException.class,
                () -> service.confirmOnlinePayment("D1", "weixin", new BigDecimal("27.99")));
        verifyNoInteractions(tables);
    }

    @Test
    void successfulAndDuplicateCallback_shouldOnlySettleOnce() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), StoreOrderDO.class);
        StoreOrderDO pending = StoreOrderDO.builder().id(1L).orderId("D1").dineType(1).tableId(2L)
                .dineModel(2).orderState(60).stateVersion(1).paid(0).payType("online_pending_weixin")
                .payableAmount(new BigDecimal("28.00")).build();
        StoreOrderDO settled = StoreOrderDO.builder().id(1L).orderId("D1").dineType(1).tableId(2L)
                .dineModel(2).orderState(70).stateVersion(2).paid(1).payType("weixin")
                .payableAmount(new BigDecimal("28.00")).build();
        when(orders.selectOne(any(LambdaQueryWrapper.class))).thenReturn(pending, settled);
        when(orders.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.confirmOnlinePayment("D1", "weixin", new BigDecimal("28.00"));
            service.confirmOnlinePayment("D1", "weixin", new BigDecimal("28.00"));
            verify(orders).update(isNull(), any(LambdaUpdateWrapper.class));
            verify(lotteryReceipts).capture(eq(pending), eq(new BigDecimal("28.00")), any(java.time.LocalDateTime.class));
            verify(tables).markSettled(2L);
            verify(logs).create(eq(0L), eq(1L), eq("ONLINE_PAYMENT"), anyString(), isNull());
            verify(reminders).closeByOrder(1L, "PAYMENT_ASSISTANCE");
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }
}
