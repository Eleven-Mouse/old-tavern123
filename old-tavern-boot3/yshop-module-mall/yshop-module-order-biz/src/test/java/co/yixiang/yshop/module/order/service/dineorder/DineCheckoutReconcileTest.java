package co.yixiang.yshop.module.order.service.dineorder;

import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineCheckoutReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DineCheckoutReconcileTest {
    @Mock private TableRuntimeApi tables;
    @Mock private StoreOrderMapper orders;
    @Mock private DineOrderService dineOrders;
    @Mock private StoreOrderStatusService logs;
    @Mock private OperationReminderApi reminders;
    @Mock private WebSocketSenderApi websocket;
    @Mock private PlatformTransactionManager transactions;
    @Mock private DinePaymentGateway gateway;
    @InjectMocks private DineCheckoutService checkout;
    private DineCheckoutReqVO req;
    private StoreOrderDO order;

    @BeforeAll
    static void initializeMapper() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), StoreOrderDO.class);
    }

    @BeforeEach
    void setup() {
        req = new DineCheckoutReqVO();
        req.setOrderId("D1"); req.setTableId(1L); req.setTableSessionToken("session");
        order = StoreOrderDO.builder().id(10L).orderId("D1").tableId(1L).tableCode("A1").shopId(1L)
                .orderState(60).stateVersion(2).paid(0).payType("online_pending_weixin")
                .onlinePayChannel("wx_miniapp").payableAmount(new BigDecimal("28.00")).build();
        when(orders.selectOne(any(LambdaQueryWrapper.class))).thenReturn(order);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void cleanup() { TransactionSynchronizationManager.clearSynchronization(); }

    @Test
    void paidOrder_shouldSettleWithoutClosingOrCallingWaiter() {
        when(gateway.query(order)).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.PAID, new BigDecimal("28.00")));
        assertEquals("SETTLED", checkout.reconcile(req, true).get("status"));
        verify(dineOrders).confirmOnlinePayment("D1", "weixin", new BigDecimal("28.00"));
        verify(gateway, never()).close(any());
        verifyNoInteractions(reminders, transactions);
    }

    @Test
    void closeTimeoutAndUnknownQuery_shouldKeepOnlinePending() {
        when(gateway.query(order)).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNPAID, null))
                .thenThrow(new IllegalStateException("timeout"));
        doThrow(new IllegalStateException("timeout")).when(gateway).close(order);
        assertEquals("PENDING", checkout.reconcile(req, true).get("status"));
        verify(orders, never()).update(isNull(), any(LambdaUpdateWrapper.class));
        verifyNoInteractions(reminders, transactions, dineOrders);
    }

    @Test
    void paymentWinsRaceWithClose_shouldSettleInsteadOfSwitchingOffline() {
        when(gateway.query(order)).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNPAID, null),
                new DinePaymentGateway.Result(DinePaymentGateway.State.PAID, new BigDecimal("28.00")));
        assertEquals("SETTLED", checkout.reconcile(req, true).get("status"));
        verify(gateway).close(order);
        verify(dineOrders).confirmOnlinePayment("D1", "weixin", new BigDecimal("28.00"));
        verifyNoInteractions(reminders, transactions);
    }

    @Test
    void confirmedClosed_shouldSwitchOfflineAndNotifyWaiterInTransaction() {
        when(gateway.query(order)).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNPAID, null),
                new DinePaymentGateway.Result(DinePaymentGateway.State.CLOSED, null));
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(orders.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        assertEquals("OFFLINE", checkout.reconcile(req, true).get("status"));
        verify(transactions).commit(any());
        verify(reminders).createOrReopen(eq(1L), eq(10L), eq("PAYMENT_ASSISTANCE"), anyString(), anyString());
        verify(dineOrders).publishOrderSync(10L);
    }

    @Test
    void queryOnly_shouldNeverCloseUnpaidOrder() {
        when(gateway.query(order)).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNPAID, null));
        assertEquals("PENDING", checkout.reconcile(req, false).get("status"));
        verify(gateway, never()).close(any());
        verifyNoInteractions(transactions, reminders);
    }

    @Test
    void settledAndClearedTable_shouldAllowOriginalPaymentCredentialToReadResult() {
        order.setPaid(1); order.setPayType("weixin"); order.setOrderState(70);
        order.setOnlinePaySessionHash(DigestUtil.sha256Hex("session"));
        doThrow(new ServiceException(400, "桌台会话失效")).when(tables).validateAccess(1L, "session");
        assertEquals("SETTLED", checkout.reconcile(req, false).get("status"));
        verifyNoInteractions(gateway, transactions, reminders);
    }

    @Test
    void expiredAndWrongCredential_shouldNotQueryOrClosePayment() {
        order.setOnlinePaySessionHash(DigestUtil.sha256Hex("another-session"));
        doThrow(new ServiceException(400, "桌台会话失效")).when(tables).validateAccess(1L, "session");
        assertThrows(ServiceException.class, () -> checkout.reconcile(req, true));
        verifyNoInteractions(gateway, transactions, reminders);
    }

    @Test
    void concurrentOrderChange_shouldRollbackWithoutCallingWaiter() {
        when(gateway.query(order)).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.CLOSED, null));
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        assertThrows(ServiceException.class, () -> checkout.reconcile(req, true));
        verify(transactions).rollback(any());
        verifyNoInteractions(reminders, dineOrders);
    }

    @Test
    void wechatOrderNotExistConfirmedTwice_shouldSwitchOfflineWithoutClose() {
        when(gateway.query(order)).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.NOT_FOUND, null),
                new DinePaymentGateway.Result(DinePaymentGateway.State.NOT_FOUND, null));
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(orders.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        assertEquals("OFFLINE", checkout.reconcile(req, true).get("status"));
        verify(gateway, never()).close(any());
        verify(reminders).createOrReopen(eq(1L), eq(10L), eq("PAYMENT_ASSISTANCE"), anyString(), anyString());
    }

    @Test
    void wechatOrderNotExistQueryOnly_shouldStayPending() {
        when(gateway.query(order)).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.NOT_FOUND, null));
        assertEquals("PENDING", checkout.reconcile(req, false).get("status"));
        verify(gateway, never()).close(any());
        verifyNoInteractions(transactions, reminders, dineOrders);
    }

    @Test
    void aliAlreadyClosedWithUnknownReason_shouldNotSwitchOffline() {
        when(gateway.query(order)).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.CLOSED_UNVERIFIED, null));
        assertEquals("PENDING", checkout.reconcile(req, true).get("status"));
        verify(gateway, never()).close(any());
        verifyNoInteractions(transactions, reminders, dineOrders);
    }

    @Test
    void aliVerifiedUnpaidClosureAndClosedQuery_shouldSwitchOffline() {
        order.setPayType("online_pending_alipay"); order.setOnlinePayChannel("ali_h5");
        when(gateway.query(order)).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNPAID, null),
                new DinePaymentGateway.Result(DinePaymentGateway.State.CLOSED_UNVERIFIED, null));
        when(gateway.close(order)).thenReturn(true);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(orders.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        assertEquals("OFFLINE", checkout.reconcile(req, true).get("status"));
        verify(reminders).createOrReopen(eq(1L), eq(10L), eq("PAYMENT_ASSISTANCE"), anyString(), anyString());
    }
}
