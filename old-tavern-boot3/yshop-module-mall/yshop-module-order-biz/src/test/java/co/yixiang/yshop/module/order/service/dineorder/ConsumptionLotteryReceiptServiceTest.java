package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.DineOrderBatchDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.DineOrderBatchMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class ConsumptionLotteryReceiptServiceTest {
    private final DineOrderBatchMapper batches = mock(DineOrderBatchMapper.class);
    private final StoreOrderCartInfoMapper items = mock(StoreOrderCartInfoMapper.class);
    private final ConsumptionLotterySnapshotService snapshots = mock(ConsumptionLotterySnapshotService.class);
    private final ConsumptionLotteryReceiptService service = new ConsumptionLotteryReceiptService(batches, items, snapshots);

    @Test void newModelSnapshotsConfirmedAmountAndExistingDetails() {
        var order = StoreOrderDO.builder().id(1L).dineModel(2).build();
        var batch = new DineOrderBatchDO(); var item = new StoreOrderCartInfoDO();
        when(batches.selectList(any())).thenReturn(List.of(batch)); when(items.selectList(any())).thenReturn(List.of(item));
        var time = LocalDateTime.of(2026, 11, 3, 12, 0);
        service.capture(order, new BigDecimal("98.00"), time);
        verify(snapshots).capture(1L, new BigDecimal("98.00"), time, List.of(batch), List.of(item));
    }

    @Test void legacyModelDoesNotInventCustomers() {
        service.capture(StoreOrderDO.builder().id(1L).dineModel(1).build(), BigDecimal.TEN, LocalDateTime.now());
        verifyNoInteractions(batches, items, snapshots);
    }

    @Test void snapshotFailureWarnsAgainstChargingAgain() {
        var order = StoreOrderDO.builder().id(1L).dineModel(2).build();
        when(batches.selectList(any())).thenReturn(List.of()); when(items.selectList(any())).thenReturn(List.of());
        doThrow(new IllegalStateException("database unavailable")).when(snapshots).capture(anyLong(), any(), any(), anyList(), anyList());
        var error = assertThrows(RuntimeException.class, () -> service.capture(order, BigDecimal.TEN, LocalDateTime.now()));
        assertTrue(error.getMessage().contains("请勿再次收款"));
    }
}
