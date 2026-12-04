package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.TableMergeReleaseReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.*;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.production.*;
import co.yixiang.yshop.module.order.dal.mysql.accounting.DineProductionEventMapper;
import co.yixiang.yshop.module.order.service.accounting.*;
import co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService;
import co.yixiang.yshop.module.member.api.benefit.*;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TableMergeReleaseTest {
    @BeforeAll
    static void metadata() {
        var configuration = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        for (Class<?> type : List.of(StoreOrderDO.class, StoreOrderCartInfoDO.class, DineOrderBatchDO.class,
                TableOperationDO.class, KitchenPrintTaskDO.class,
                co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO.class,
                co.yixiang.yshop.module.order.dal.dataobject.production.DineServingEventDO.class,
                co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO.class)) {
            com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                    new org.apache.ibatis.builder.MapperBuilderAssistant(configuration, type.getSimpleName()), type);
        }
    }

    @Test
    void mergeMovesBatchesWithoutResettingProgressAndReplaysAfterSourceReopens() {
        var f = new Fixture();
        assertEquals(20L, f.service.mergeAndRelease(f.req, 9L));
        assertEquals(20L, f.batch.getOrderId());
        assertEquals(2L, f.batch.getTableId());
        assertEquals(1, f.batch.getBatchNo());
        assertEquals(1001L, f.batch.getMemberId());
        assertEquals(40, f.batch.getState());
        verify(f.gifts).reassignOrder(10L, 20L);
        verify(f.drinks).reassignOrder(10L, 20L);
        verify(f.runtime).releaseMergedSource(1L, 2L, 100L, 200L);
        verify(f.runtime, never()).transferSession(anyLong(), anyLong(), anyBoolean());
        verify(f.progress).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        verify(f.progress, never()).insert(any(co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO.class));
        assertEquals("MERGE_RELEASE", f.saved.get().getAction());
        assertNotNull(f.saved.get().getBeforeData());
        assertNotNull(f.saved.get().getAfterData());
        // 新客已在原桌开台，原请求重放应先返回原结果，不再检查或清理新会话。
        doThrow(new ServiceException(409, "已重新开台")).when(f.runtime).requireIndependentSession(1L, 100L);
        assertEquals(20L, f.service.mergeAndRelease(f.req, 9L));
        verify(f.runtime, times(1)).releaseMergedSource(anyLong(), anyLong(), anyLong(), anyLong());
        assertThrows(ServiceException.class, () -> f.service.mergeAndRelease(f.req, 8L));
        f.req.setReason("换了原因");
        assertThrows(ServiceException.class, () -> f.service.mergeAndRelease(f.req, 9L));
    }

    @Test
    void staleSessionOrLegacyGroupStopsBeforeOrderMutation() {
        var f = new Fixture();
        doThrow(new ServiceException(409, "旧会话或旧桌组")).when(f.runtime).requireIndependentSession(1L, 100L);
        assertThrows(ServiceException.class, () -> f.service.mergeAndRelease(f.req, 9L));
        verifyNoInteractions(f.batches, f.items, f.gifts);
    }

    @Test
    void mergeAppendsAfterHighestBatchNumberEvenWhenSplittingLeftGaps() {
        var f = new Fixture();
        var remaining = new DineOrderBatchDO(); remaining.setOrderId(20L); remaining.setBatchNo(4);
        when(f.batches.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(f.batch), List.of(remaining));
        f.service.mergeAndRelease(f.req, 9L);
        assertEquals(5, f.batch.getBatchNo());
    }

    @Test
    void staleOrderVersionCannotMerge() {
        var f = new Fixture(); f.req.setExpectedVersions(Map.of(10L, 2, 20L, 4));
        assertThrows(ServiceException.class, () -> f.service.mergeAndRelease(f.req, 9L));
        verify(f.batches, never()).updateById(any());
        verify(f.runtime, never()).releaseMergedSource(anyLong(), anyLong(), anyLong(), anyLong());
    }

    @Test
    void paidPendingCheckoutAndMixedModelsCannotMerge() {
        for (int mode = 0; mode < 4; mode++) {
            var f = new Fixture();
            if (mode == 0) f.target.setPaid(1);
            if (mode == 1) f.target.setOrderState(60);
            if (mode == 2) f.target.setPayType("table_checkout_offline");
            if (mode == 3) f.source.setDineModel(1);
            assertThrows(ServiceException.class, () -> f.service.mergeAndRelease(f.req, 9L));
            verify(f.runtime, never()).releaseMergedSource(anyLong(), anyLong(), anyLong(), anyLong());
            verify(f.batches, never()).updateById(any());
        }
    }

    @Test
    void mismatchedOrderSessionCannotMerge() {
        var f = new Fixture(); f.source.setTableSessionId(99L);
        assertThrows(ServiceException.class, () -> f.service.mergeAndRelease(f.req, 9L));
        verify(f.batches, never()).updateById(any());
    }

    @Test
    void amountDiscountOrQuantityMismatchNeverReleasesSource() {
        for (int mode = 0; mode < 3; mode++) {
            var f = new Fixture();
            if (mode == 0) f.merged.setPayPrice(new BigDecimal("29.99"));
            if (mode == 1) f.merged.setCouponPrice(BigDecimal.ONE);
            if (mode == 2) f.merged.setTotalNum(2);
            assertThrows(ServiceException.class, () -> f.service.mergeAndRelease(f.req, 9L));
            verify(f.runtime, never()).releaseMergedSource(anyLong(), anyLong(), anyLong(), anyLong());
            verify(f.operations, never()).insert(any(TableOperationDO.class));
        }
    }

    @Test
    void changedSourceOrFailedReleaseDoesNotSaveSuccessOrNotify() {
        var f = new Fixture();
        when(f.orders.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(0);
        assertThrows(ServiceException.class, () -> f.service.mergeAndRelease(f.req, 9L));
        verify(f.runtime, never()).releaseMergedSource(anyLong(), anyLong(), anyLong(), anyLong());
        verifyNoInteractions(f.sync);
        var other = new Fixture();
        doThrow(new ServiceException(409, "源会话已变化")).when(other.runtime).releaseMergedSource(1L, 2L, 100L, 200L);
        assertThrows(ServiceException.class, () -> other.service.mergeAndRelease(other.req, 9L));
        verify(other.operations, never()).insert(any(TableOperationDO.class));
        verifyNoInteractions(other.sync);
    }

    private static class Fixture {
        final TableRuntimeApi runtime = mock(TableRuntimeApi.class);
        final StoreOrderMapper orders = mock(StoreOrderMapper.class);
        final StoreOrderCartInfoMapper items = mock(StoreOrderCartInfoMapper.class);
        final TableOperationMapper operations = mock(TableOperationMapper.class);
        final DineOrderService sync = mock(DineOrderService.class);
        final DineOrderBatchMapper batches = mock(DineOrderBatchMapper.class);
        final DineProductionMapper progress = mock(DineProductionMapper.class);
        final MemberBatchGiftApi gifts = mock(MemberBatchGiftApi.class);
        final MemberDrinkBenefitApi drinks = mock(MemberDrinkBenefitApi.class);
        final StoreOrderDO source = order(10L, 1L, 100L, 3, 1, "10.00");
        final StoreOrderDO target = order(20L, 2L, 200L, 4, 2, "20.00");
        final StoreOrderDO merged = order(20L, 2L, 200L, 5, 3, "30.00");
        final AtomicReference<TableOperationDO> saved = new AtomicReference<>();
        final DineOrderBatchDO batch = new DineOrderBatchDO();
        final TableMergeReleaseReqVO req = new TableMergeReleaseReqVO();
        final TableOperationService service = new TableOperationService(runtime, orders, items, operations, sync,
                mock(DineItemSnapshotService.class), mock(DineProductionTransferService.class), mock(CustomerAttributionService.class));

        Fixture() {
            ReflectionTestUtils.setField(service, "batches", batches);
            ReflectionTestUtils.setField(service, "batchOrders", mock(DineBatchService.class));
            ReflectionTestUtils.setField(service, "production", progress);
            ReflectionTestUtils.setField(service, "productionEvents", mock(DineProductionEventMapper.class));
            ReflectionTestUtils.setField(service, "servingEvents", mock(DineServingEventMapper.class));
            ReflectionTestUtils.setField(service, "printTasks", mock(KitchenPrintTaskMapper.class));
            ReflectionTestUtils.setField(service, "batchGifts", gifts);
            ReflectionTestUtils.setField(service, "drinkBenefits", drinks);
            when(runtime.lockTables(anyList())).thenReturn(List.of(
                    new TableRuntimeApi.TableState(1L, 1L, "A01", 2, 10L, null),
                    new TableRuntimeApi.TableState(2L, 1L, "B02", 2, 20L, null)));
            when(operations.selectOne(any())).thenAnswer(call -> saved.get());
            when(operations.insert(any(TableOperationDO.class))).thenAnswer(call -> { saved.set(call.getArgument(0)); return 1; });
            when(orders.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                    .thenReturn(List.of(source, target), List.of(), List.of(merged));
            when(orders.selectById(20L)).thenReturn(merged);
            when(orders.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);
            batch.setId(101L); batch.setOrderId(10L); batch.setBatchNo(0); batch.setMemberId(1001L); batch.setState(40);
            when(batches.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(batch));
            when(batches.selectCount(any())).thenReturn(1L);
            req.setAction("MERGE"); req.setSourceTableId(1L); req.setTargetTableId(2L);
            req.setExpectedSourceSessionId(100L); req.setExpectedTargetSessionId(200L);
            req.setExpectedVersions(Map.of(10L, 3, 20L, 4)); req.setRequestId("merge-release-001"); req.setReason("客人全部搬到B02");
        }
    }

    private static StoreOrderDO order(Long id, Long table, Long session, int version, int count, String amount) {
        return StoreOrderDO.builder().id(id).orderId("ORDER" + id).tableId(table).tableSessionId(session)
                .dineType(1).dineModel(2).paid(0).orderState(20).stateVersion(version).totalNum(count)
                .totalPrice(new BigDecimal(amount)).payPrice(new BigDecimal(amount)).build();
    }
}
