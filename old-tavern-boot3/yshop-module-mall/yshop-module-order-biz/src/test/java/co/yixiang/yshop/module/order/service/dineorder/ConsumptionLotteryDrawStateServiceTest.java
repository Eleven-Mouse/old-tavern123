package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConsumptionLotteryDrawStateServiceTest {
    @org.junit.jupiter.api.BeforeAll static void mapping() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), "lottery"), ConsumptionLotteryEntryDO.class);
    }
    private final ConsumptionLotteryEntryMapper entries = mock(ConsumptionLotteryEntryMapper.class);
    private final ConsumptionLotteryOrderMapper snapshots = mock(ConsumptionLotteryOrderMapper.class);
    private final StoreOrderMapper orders = mock(StoreOrderMapper.class);
    private final ConsumptionLotteryDrawStateService service = new ConsumptionLotteryDrawStateService(entries, snapshots, orders);
    private ConsumptionLotteryEntryDO entry;
    private ConsumptionLotteryOrderDO snapshot;
    private StoreOrderDO order;

    @BeforeEach void setup() {
        entry = new ConsumptionLotteryEntryDO(); entry.setId(1L); entry.setOrderId(2L); entry.setMemberId(3L); entry.setLotteryOrderId(4L); entry.setQualified(1);
        snapshot = new ConsumptionLotteryOrderDO(); snapshot.setId(4L); snapshot.setOrderId(2L); snapshot.setCustomerCount(1);
        snapshot.setReceivedAmount(new BigDecimal("98.00")); snapshot.setThresholdAmount(new BigDecimal("98.00"));
        snapshot.setConfirmedAt(LocalDateTime.now().minusMinutes(1)); snapshot.setDeadlineAt(snapshot.getConfirmedAt().plusMinutes(10));
        order = new StoreOrderDO(); order.setPaid(1); order.setPayableAmount(new BigDecimal("98.00"));
        when(entries.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(entry);
    }
    private void withOrder() {
        when(snapshots.selectById(4L)).thenReturn(snapshot); when(orders.selectById(2L)).thenReturn(order);
    }
    @Test void drawPersistsOnceAndReturnsSamePrizeOnReplay() {
        withOrder(); when(entries.updateById(any(ConsumptionLotteryEntryDO.class))).thenReturn(1);
        var first = service.draw(1L, 3L); var prize = first.getPrizeAmount();
        snapshot.setConfirmedAt(LocalDateTime.now().minusMinutes(20)); snapshot.setDeadlineAt(snapshot.getConfirmedAt().plusMinutes(10));
        assertEquals(prize, service.draw(1L, 3L).getPrizeAmount());
        assertEquals("PENDING", first.getGrantStatus()); verify(entries, times(1)).updateById(entry);
        verify(entries, times(2)).selectOne(argThat((com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ConsumptionLotteryEntryDO> query) -> query.getSqlSegment().contains("FOR UPDATE")));
    }
    @Test void rejectsWrongIdentityAndExpiredOrUnpaidOrder() {
        assertThrows(RuntimeException.class, () -> service.draw(1L, 99L));
        withOrder(); snapshot.setConfirmedAt(LocalDateTime.now().minusMinutes(11)); snapshot.setDeadlineAt(snapshot.getConfirmedAt().plusMinutes(10));
        assertThrows(RuntimeException.class, () -> service.draw(1L, 3L));
        order.setPaid(0); assertThrows(RuntimeException.class, () -> service.draw(1L, 3L));
        verify(entries, never()).updateById(any(ConsumptionLotteryEntryDO.class));
    }
    @Test void rejectsAmountMismatch() {
        withOrder(); order.setPayableAmount(new BigDecimal("97.99"));
        assertThrows(RuntimeException.class, () -> service.draw(1L, 3L));
        verify(entries, never()).updateById(any(ConsumptionLotteryEntryDO.class));
    }

    @Test void concurrentDrawsReturnOneSavedResultWhenRowLockSerializesTransactions() throws Exception {
        withOrder();
        var lock = new java.util.concurrent.locks.ReentrantLock();
        when(entries.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenAnswer(call -> { lock.lock(); return entry; });
        when(entries.updateById(any(ConsumptionLotteryEntryDO.class))).thenReturn(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.Callable<BigDecimal> request = () -> {
            try { return service.draw(1L, 3L).getPrizeAmount(); }
            finally { if (lock.isHeldByCurrentThread()) lock.unlock(); }
        };
        try {
            var first = executor.submit(request); var second = executor.submit(request);
            assertEquals(first.get(5, java.util.concurrent.TimeUnit.SECONDS), second.get(5, java.util.concurrent.TimeUnit.SECONDS));
            verify(entries, times(1)).updateById(entry);
        } finally { executor.shutdownNow(); }
    }
}
