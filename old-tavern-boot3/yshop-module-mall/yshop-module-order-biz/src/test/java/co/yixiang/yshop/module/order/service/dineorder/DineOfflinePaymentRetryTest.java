package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderConfirmPaymentReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorderstatus.StoreOrderStatusMapper;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DineOfflinePaymentRetryTest {
    @Mock private StoreOrderMapper orders;
    @Mock private StoreOrderStatusMapper audit;
    @Mock private StoreOrderStatusService logs;
    @Mock private TableRuntimeApi tables;
    @Mock private OperationReminderApi reminders;
    @Mock private ConsumptionLotteryReceiptService lotteryReceipts;
    @InjectMocks private DineOrderServiceImpl service;

    @BeforeEach
    void initMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), StoreOrderDO.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), StoreOrderStatusDO.class);
    }

    private StoreOrderDO settled() {
        return StoreOrderDO.builder().id(1L).dineType(1).tableId(2L).orderState(70)
                .stateVersion(8).paid(1).payType("offline").payOfflineOperatorId(3L)
                .payableAmount(new BigDecimal("46.00")).build();
    }

    private DineOrderConfirmPaymentReqVO request() {
        var req = new DineOrderConfirmPaymentReqVO();
        req.setExpectedVersion(7);
        req.setRequestId("retry-1");
        return req;
    }

    private void reads(StoreOrderDO initial, StoreOrderDO locked) {
        when(orders.selectById(1L)).thenReturn(initial);
        when(orders.selectOne(any(LambdaQueryWrapper.class))).thenReturn(locked);
    }

    private void receipt(String message) {
        when(audit.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
                StoreOrderStatusDO.builder().oid(1L).operatorId(3L).changeType("OFFLINE_PAYMENT")
                        .changeMessage(message).build()));
    }

    @Test
    void firstConfirmation_shouldUseLockedAmountAndWriteOnce() {
        var initial = settled(); initial.setTotalPrice(new BigDecimal("90.00"));
        initial.setOrderState(60); initial.setStateVersion(7); initial.setPaid(0);
        var current = settled();
        current.setOrderState(60); current.setStateVersion(7); current.setPaid(0);
        current.setTotalPrice(new BigDecimal("76.00")); current.setGiftAmount(new BigDecimal("30.00"));
        reads(initial, current);
        when(orders.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.confirmOfflinePayment(1L, 3L, request());
            verify(orders).update(isNull(), any(LambdaUpdateWrapper.class));
            verify(logs).create(3L, 1L, "OFFLINE_PAYMENT", "确认线下到账，应收=46.00;requestId=retry-1", null);
            verify(tables).markSettled(2L);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void newDineOrderSnapshotsConfirmedAmount() {
        var current = settled(); current.setDineModel(2); current.setOrderState(60); current.setStateVersion(7);
        current.setPaid(0); current.setTotalPrice(new BigDecimal("76.00")); current.setGiftAmount(new BigDecimal("30.00"));
        reads(current, current);
        when(orders.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.confirmOfflinePayment(1L, 3L, request());
            verify(lotteryReceipts).capture(eq(current), eq(new BigDecimal("46.00")), any(java.time.LocalDateTime.class));
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }

    @Test
    void successfulRequestRetry_shouldReturnWithoutWritingAgain() {
        reads(settled(), settled());
        receipt("确认线下到账，应收=46.00;requestId=retry-1");
        assertDoesNotThrow(() -> service.confirmOfflinePayment(1L, 3L, request()));
        verify(orders, never()).update(any(), any());
        verifyNoInteractions(logs, reminders);
        verify(tables, never()).refresh(anyLong(), anyBoolean());
    }

    @Test
    void concurrentRetry_shouldReadCommittedReceiptAfterLock() {
        var stale = settled();
        stale.setOrderState(60); stale.setStateVersion(7); stale.setPaid(0);
        reads(stale, settled());
        receipt("确认线下到账，应收=46.00;requestId=retry-1");
        assertDoesNotThrow(() -> service.confirmOfflinePayment(1L, 3L, request()));
        verify(orders).selectOne(argThat((LambdaQueryWrapper<StoreOrderDO> query) ->
                query.getSqlSegment().contains("FOR UPDATE")));
        verify(audit).selectList(argThat((LambdaQueryWrapper<StoreOrderStatusDO> query) ->
                query.getSqlSegment().contains("FOR UPDATE")));
        verify(orders, never()).update(any(), any());
    }

    @Test
    void differentOperator_shouldNotReplay() {
        reads(settled(), settled());
        assertThrows(ServiceException.class, () -> service.confirmOfflinePayment(1L, 4L, request()));
        verify(orders, never()).update(any(), any());
    }

    @Test
    void differentVersion_shouldNotReplay() {
        reads(settled(), settled());
        var req = request(); req.setExpectedVersion(6);
        assertThrows(ServiceException.class, () -> service.confirmOfflinePayment(1L, 3L, req));
    }

    @Test
    void requestIdPrefix_shouldNotReplayAnotherRequest() {
        reads(settled(), settled());
        receipt("确认线下到账，应收=46.00;requestId=retry-10");
        assertThrows(ServiceException.class, () -> service.confirmOfflinePayment(1L, 3L, request()));
    }

    @Test
    void requestIdContainingDelimiter_shouldNotMatchOnlyItsSuffix() {
        reads(settled(), settled());
        receipt("确认线下到账，应收=46.00;requestId=another;requestId=retry-1");
        assertThrows(ServiceException.class, () -> service.confirmOfflinePayment(1L, 3L, request()));
    }

    @Test
    void missingReceipt_shouldNotTreatPaidOrderAsSameRequest() {
        reads(settled(), settled());
        assertThrows(ServiceException.class, () -> service.confirmOfflinePayment(1L, 3L, request()));
    }

    @Test
    void onlinePayment_shouldNotReplayAsOffline() {
        var order = settled(); order.setPayType("weixin");
        reads(order, order);
        assertThrows(ServiceException.class, () -> service.confirmOfflinePayment(1L, 3L, request()));
    }

    @Test
    void tableReceipt_shouldNotReplayAsSingleOrder() {
        reads(settled(), settled());
        receipt("整桌确认线下到账，应收=46.00;requestId=retry-1");
        assertThrows(ServiceException.class, () -> service.confirmOfflinePayment(1L, 3L, request()));
    }
}
