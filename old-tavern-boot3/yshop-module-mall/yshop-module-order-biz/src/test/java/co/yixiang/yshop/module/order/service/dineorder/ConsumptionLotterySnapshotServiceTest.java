package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryEntryDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.DineOrderBatchDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryEntryMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryOrderMapper;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConsumptionLotterySnapshotServiceTest {
    private final ConsumptionLotteryOrderMapper snapshots = mock(ConsumptionLotteryOrderMapper.class);
    private final ConsumptionLotteryEntryMapper entries = mock(ConsumptionLotteryEntryMapper.class);
    private final ConsumptionLotterySnapshotService service = new ConsumptionLotterySnapshotService(snapshots, entries);
    private final LocalDateTime now = LocalDateTime.of(2026, 11, 3, 12, 0);

    @Test void capturesDistinctCustomersAndExactThreshold() {
        var a = batch(1L, 4L); var b = batch(2L, 4L); var c = batch(3L, 5L);
        when(snapshots.insert(any(ConsumptionLotteryOrderDO.class))).thenAnswer(call -> {
            call.<ConsumptionLotteryOrderDO>getArgument(0).setId(9L); return 1;
        });
        when(entries.insert(any(ConsumptionLotteryEntryDO.class))).thenReturn(1);
        service.capture(10L, new BigDecimal("196.00"), now, List.of(a,b,c), List.of(item(1L),item(2L),item(3L)));
        verify(snapshots).insert(argThat((ConsumptionLotteryOrderDO x) -> x.getCustomerCount() == 2
                && x.getThresholdAmount().compareTo(new BigDecimal("196.00")) == 0 && x.getDeadlineAt().equals(now.plusMinutes(10))));
        verify(entries, times(2)).insert(argThat((ConsumptionLotteryEntryDO x) -> x.getQualified() == 1 && x.getLotteryOrderId() == 9L));
    }
    @Test void replayDoesNotIssueAgainAndRejectsChangedAmount() {
        var existing = new ConsumptionLotteryOrderDO(); existing.setReceivedAmount(new BigDecimal("98.00")); existing.setConfirmedAt(now);
        when(snapshots.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(existing);
        service.capture(10L, new BigDecimal("98.00"), now, List.of(), List.of());
        assertThrows(IllegalStateException.class, () -> service.capture(10L, new BigDecimal("99.00"), now, List.of(), List.of()));
        verifyNoInteractions(entries);
    }
    @Test void missingBatchMustNotInventHistoricalIdentity() {
        assertThrows(IllegalStateException.class, () -> service.capture(10L, BigDecimal.TEN, now, List.of(), List.of(item(9L))));
        verify(snapshots, never()).insert(any(ConsumptionLotteryOrderDO.class));
        verifyNoInteractions(entries);
    }
    private DineOrderBatchDO batch(Long id, Long member) {
        var b = new DineOrderBatchDO(); b.setId(id); b.setOrderId(10L); b.setMemberId(member); b.setState(50); return b;
    }
    private StoreOrderCartInfoDO item(Long batch) {
        return StoreOrderCartInfoDO.builder().oid(10L).batchId(batch).number(1).build();
    }
}
