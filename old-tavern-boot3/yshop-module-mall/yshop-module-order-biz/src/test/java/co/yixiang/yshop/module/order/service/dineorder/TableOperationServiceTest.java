package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.TableOperationReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.DineOrderBatchDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.KitchenPrintTaskDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.TableOperationDO;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineServingEventDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.*;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.service.accounting.DineItemSnapshotService;
import co.yixiang.yshop.module.order.service.accounting.DineProductionTransferService;
import co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService;
import co.yixiang.yshop.module.member.api.benefit.MemberBatchGiftApi;
import co.yixiang.yshop.module.member.api.benefit.MemberDrinkBenefitApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TableOperationServiceTest {
    @BeforeAll
    static void initLambdaMetadata() {
        var configuration = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        for (Class<?> type : List.of(StoreOrderDO.class, StoreOrderCartInfoDO.class, DineOrderBatchDO.class,
                KitchenPrintTaskDO.class, DineProductionDO.class, DineProductionEventDO.class,
                DineServingEventDO.class, TableOperationDO.class)) {
            com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                    new org.apache.ibatis.builder.MapperBuilderAssistant(configuration, type.getSimpleName()), type);
        }
    }

    @Test
    void planSplit_shouldKeepQuantityAndAmountConserved() {
        StoreOrderDO order = StoreOrderDO.builder().id(1L).paid(0).orderState(20).totalNum(3)
                .totalPrice(new BigDecimal("26.00")).payPrice(new BigDecimal("26.00")).build();
        StoreOrderCartInfoDO beer = StoreOrderCartInfoDO.builder().id(11L).number(2).price(new BigDecimal("10.00")).build();
        StoreOrderCartInfoDO snack = StoreOrderCartInfoDO.builder().id(12L).number(1).price(new BigDecimal("6.00")).build();
        TableOperationReqVO.Allocation allocation = new TableOperationReqVO.Allocation();
        allocation.setItemId(11L); allocation.setQuantity(1);

        TableOperationService.SplitPlan plan = TableOperationService.planSplit(order, List.of(beer, snack), List.of(allocation));

        assertEquals(1, plan.quantity());
        assertEquals(new BigDecimal("10.00"), plan.amount());
        assertEquals(1, plan.quantities().get(11L));
    }

    @Test
    void clearChecksBusinessSessionAndReplaysOriginalResultAfterReopening() {
        var tables = mock(TableRuntimeApi.class);
        var orders = mock(StoreOrderMapper.class);
        var operations = mock(TableOperationMapper.class);
        var service = new TableOperationService(tables, orders, mock(StoreOrderCartInfoMapper.class), operations,
                mock(DineOrderService.class), mock(DineItemSnapshotService.class), mock(DineProductionTransferService.class), mock(CustomerAttributionService.class));
        var contexts = mock(co.yixiang.yshop.module.store.api.table.TableBillContextApi.class);
        ReflectionTestUtils.setField(service, "billContexts", contexts);
        var previous = new AtomicReference<TableOperationDO>();
        when(operations.selectOne(any())).thenAnswer(call -> previous.get());
        when(operations.insert(any())).thenAnswer(call -> { previous.set(call.getArgument(0)); return 1; });
        when(tables.lockTables(anyList())).thenReturn(List.of(new TableRuntimeApi.TableState(5L, 1L, "A05", 6, null, null)));
        when(contexts.current(5L)).thenReturn(new co.yixiang.yshop.module.store.api.table.TableBillContextApi.Context(5L, 1L, "A05", 101L));
        var request = new co.yixiang.yshop.module.order.controller.app.staff.StaffTableOperationController.ClearRequest(5L, 100L, "clear-request");
        assertThrows(ServiceException.class, () -> service.clear(request, 9L));
        verify(tables, never()).refresh(anyLong(), anyBoolean());
        when(contexts.current(5L)).thenReturn(new co.yixiang.yshop.module.store.api.table.TableBillContextApi.Context(5L, 1L, "A05", 100L));
        service.clear(request, 9L);
        when(contexts.current(5L)).thenReturn(new co.yixiang.yshop.module.store.api.table.TableBillContextApi.Context(5L, 1L, "A05", 102L));
        service.clear(request, 9L);
        verify(tables, times(1)).refresh(5L, true);
        assertThrows(ServiceException.class, () -> service.clear(request, 10L));
    }

    @Test
    void planSplit_shouldRejectDiscountedOrder() {
        StoreOrderDO order = StoreOrderDO.builder().id(1L).paid(0).orderState(20).totalNum(2)
                .totalPrice(new BigDecimal("20.00")).payPrice(new BigDecimal("20.00"))
                .giftAmount(BigDecimal.ONE).build();
        StoreOrderCartInfoDO item = StoreOrderCartInfoDO.builder().id(11L).number(2).price(new BigDecimal("10.00")).build();
        TableOperationReqVO.Allocation allocation = new TableOperationReqVO.Allocation();
        allocation.setItemId(11L); allocation.setQuantity(1);

        assertThrows(ServiceException.class, () -> TableOperationService.planSplit(order, List.of(item), List.of(allocation)));
    }

    @Test
    void planSplit_rejectsDuplicateExcessAndInconsistentAmount() {
        var order = StoreOrderDO.builder().id(1L).paid(0).orderState(20).totalNum(3)
                .totalPrice(new BigDecimal("30.00")).payPrice(new BigDecimal("30.00")).build();
        var item = StoreOrderCartInfoDO.builder().id(11L).number(3).price(new BigDecimal("10.00")).build();
        var allocation = new TableOperationReqVO.Allocation();
        allocation.setItemId(11L); allocation.setQuantity(1);
        assertThrows(ServiceException.class, () -> TableOperationService.planSplit(order, List.of(item), List.of(allocation, allocation)));
        allocation.setQuantity(4);
        assertThrows(ServiceException.class, () -> TableOperationService.planSplit(order, List.of(item), List.of(allocation)));
        allocation.setQuantity(1); order.setTotalPrice(new BigDecimal("29.00"));
        assertThrows(ServiceException.class, () -> TableOperationService.planSplit(order, List.of(item), List.of(allocation)));
    }

    @Test
    void mergeV2_shouldKeepBothBatchMembersEligibleForLottery() {
        TableRuntimeApi tables = mock(TableRuntimeApi.class);
        StoreOrderMapper orders = mock(StoreOrderMapper.class);
        StoreOrderCartInfoMapper items = mock(StoreOrderCartInfoMapper.class);
        TableOperationMapper operations = mock(TableOperationMapper.class);
        DineOrderService dineOrders = mock(DineOrderService.class);
        DineItemSnapshotService accounting = mock(DineItemSnapshotService.class);
        DineProductionTransferService productionTransfer = mock(DineProductionTransferService.class);
        CustomerAttributionService attribution = mock(CustomerAttributionService.class);
        TableOperationService service = new TableOperationService(tables, orders, items, operations,
                dineOrders, accounting, productionTransfer, attribution);
        DineBatchService batchOrders = mock(DineBatchService.class);
        DineOrderBatchMapper batches = mock(DineOrderBatchMapper.class);
        MemberBatchGiftApi batchGifts = mock(MemberBatchGiftApi.class);
        MemberDrinkBenefitApi drinkBenefits = mock(MemberDrinkBenefitApi.class);
        ReflectionTestUtils.setField(service, "batchOrders", batchOrders);
        ReflectionTestUtils.setField(service, "batches", batches);
        ReflectionTestUtils.setField(service, "production", mock(co.yixiang.yshop.module.order.dal.mysql.production.DineProductionMapper.class));
        ReflectionTestUtils.setField(service, "productionEvents", mock(co.yixiang.yshop.module.order.dal.mysql.accounting.DineProductionEventMapper.class));
        ReflectionTestUtils.setField(service, "servingEvents", mock(co.yixiang.yshop.module.order.dal.mysql.production.DineServingEventMapper.class));
        ReflectionTestUtils.setField(service, "printTasks", mock(KitchenPrintTaskMapper.class));
        ReflectionTestUtils.setField(service, "batchGifts", batchGifts);
        ReflectionTestUtils.setField(service, "drinkBenefits", drinkBenefits);

        var a01 = new TableRuntimeApi.TableState(1L, 1L, "A01", 2, 10L, LocalDateTime.now());
        var b02 = new TableRuntimeApi.TableState(2L, 1L, "B02", 2, 20L, LocalDateTime.now());
        var source = StoreOrderDO.builder().id(10L).orderId("A").dineType(1).dineModel(2).paid(0)
                .orderState(20).stateVersion(3).tableId(1L).build();
        var target = StoreOrderDO.builder().id(20L).orderId("B").dineType(1).dineModel(2).paid(0)
                .orderState(20).stateVersion(4).tableId(2L).build();
        var sourceBatch = new DineOrderBatchDO();
        sourceBatch.setId(101L); sourceBatch.setOrderId(10L); sourceBatch.setBatchNo(0); sourceBatch.setMemberId(1001L); sourceBatch.setState(50);
        var targetBatch = new DineOrderBatchDO();
        targetBatch.setId(201L); targetBatch.setOrderId(20L); targetBatch.setBatchNo(0); targetBatch.setMemberId(2002L); targetBatch.setState(50);
        var sourceItem = StoreOrderCartInfoDO.builder().id(10001L).oid(10L).batchId(101L).number(1).price(new BigDecimal("98.00")).build();
        var targetItem = StoreOrderCartInfoDO.builder().id(20001L).oid(20L).batchId(201L).number(1).price(new BigDecimal("98.00")).build();

        when(tables.lockTables(anyList())).thenReturn(List.of(a01, b02));
        when(tables.ensureBusinessSession(2L)).thenReturn(900L);
        AtomicReference<TableOperationDO> savedOperation = new AtomicReference<>();
        when(operations.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenAnswer(call -> savedOperation.get());
        when(operations.insert(any(TableOperationDO.class))).thenAnswer(call -> {
            savedOperation.set(call.getArgument(0)); return 1;
        });
        when(orders.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(source), List.of(target), List.of(), List.of(target));
        when(items.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(sourceItem), List.of(targetItem), List.of(sourceItem, targetItem));
        when(batches.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(sourceBatch));
        when(batches.selectCount(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1L);
        when(orders.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);

        var req = new TableOperationReqVO();
        req.setAction("MERGE"); req.setSourceTableId(1L); req.setTargetTableId(2L);
        req.setExpectedVersions(Map.of(10L, 3, 20L, 4)); req.setRequestId("merge-a01-b02"); req.setReason("客人并桌");

        assertEquals(20L, service.operateV2(req, 9L));
        assertEquals(20L, service.operateV2(req, 9L));
        req.setReason("同一请求号的其他操作");
        assertThrows(ServiceException.class, () -> service.operateV2(req, 9L));
        assertEquals(20L, sourceBatch.getOrderId());
        assertEquals(1001L, sourceBatch.getMemberId());
        verify(batchGifts).reassignOrder(10L, 20L);
        verify(drinkBenefits).reassignOrder(10L, 20L);
        verify(tables).transferSession(1L, 2L, true);
        verify(batches, times(1)).updateById(sourceBatch);
        assertEquals(Set.of(1001L, 2002L), ConsumptionLotteryRules.eligibleMembers(
                List.of(new ConsumptionLotteryRules.Batch(sourceBatch.getId(), sourceBatch.getMemberId(), sourceBatch.getState()),
                        new ConsumptionLotteryRules.Batch(targetBatch.getId(), targetBatch.getMemberId(), targetBatch.getState())),
                List.of(new ConsumptionLotteryRules.Item(sourceBatch.getId(), 1),
                        new ConsumptionLotteryRules.Item(targetBatch.getId(), 1))));
    }

    @Test
    void splitV2_shouldConserveQuantityAndBindNewTableSession() {
        TableRuntimeApi tables = mock(TableRuntimeApi.class);
        StoreOrderMapper orders = mock(StoreOrderMapper.class);
        StoreOrderCartInfoMapper items = mock(StoreOrderCartInfoMapper.class);
        TableOperationMapper operations = mock(TableOperationMapper.class);
        DineOrderService dineOrders = mock(DineOrderService.class);
        DineItemSnapshotService accounting = mock(DineItemSnapshotService.class);
        DineProductionTransferService productionTransfer = mock(DineProductionTransferService.class);
        CustomerAttributionService attribution = mock(CustomerAttributionService.class);
        TableOperationService service = new TableOperationService(tables, orders, items, operations,
                dineOrders, accounting, productionTransfer, attribution);
        DineBatchService batchOrders = mock(DineBatchService.class);
        DineOrderBatchMapper batches = mock(DineOrderBatchMapper.class);
        var production = mock(co.yixiang.yshop.module.order.dal.mysql.production.DineProductionMapper.class);
        var printTasks = mock(KitchenPrintTaskMapper.class);
        var drinkBenefits = mock(MemberDrinkBenefitApi.class);
        ReflectionTestUtils.setField(service, "batchOrders", batchOrders);
        ReflectionTestUtils.setField(service, "batches", batches);
        ReflectionTestUtils.setField(service, "production", production);
        ReflectionTestUtils.setField(service, "productionEvents", mock(co.yixiang.yshop.module.order.dal.mysql.accounting.DineProductionEventMapper.class));
        ReflectionTestUtils.setField(service, "servingEvents", mock(co.yixiang.yshop.module.order.dal.mysql.production.DineServingEventMapper.class));
        ReflectionTestUtils.setField(service, "printTasks", printTasks);
        ReflectionTestUtils.setField(service, "batchGifts", mock(MemberBatchGiftApi.class));
        ReflectionTestUtils.setField(service, "drinkBenefits", drinkBenefits);

        var sourceTable = new TableRuntimeApi.TableState(1L, 1L, "A01", 3, 10L, LocalDateTime.now());
        var targetTable = new TableRuntimeApi.TableState(2L, 1L, "B02", 0, null, null);
        var source = StoreOrderDO.builder().id(10L).orderId("A").dineType(1).dineModel(2).paid(0)
                .orderState(40).stateVersion(3).tableId(1L).totalNum(4).totalPrice(new BigDecimal("35.00"))
                .payPrice(new BigDecimal("35.00")).payableAmount(new BigDecimal("35.00")).build();
        var beer = StoreOrderCartInfoDO.builder().id(100L).oid(10L).orderId("A").batchId(101L)
                .number(3).price(new BigDecimal("10.00")).productId(8L).spec("标准").build();
        var snack = StoreOrderCartInfoDO.builder().id(200L).oid(10L).orderId("A").batchId(101L)
                .number(1).price(new BigDecimal("5.00")).productId(9L).spec("标准").build();
        var sourceBatch = new DineOrderBatchDO();
        sourceBatch.setId(101L); sourceBatch.setOrderId(10L); sourceBatch.setBatchNo(0); sourceBatch.setMemberId(1001L);
        sourceBatch.setState(40); sourceBatch.setCouponAmount(BigDecimal.ZERO); sourceBatch.setGiftAmount(BigDecimal.ZERO);
        sourceBatch.setManualDiscount(BigDecimal.ZERO); sourceBatch.setDiscountRate(BigDecimal.ONE);
        var progress = new DineProductionDO();
        progress.setOrderId(10L); progress.setItemId(100L); progress.setMaking(0); progress.setReady(3); progress.setServed(1);
        AtomicReference<StoreOrderDO> createdOrder = new AtomicReference<>();
        AtomicReference<StoreOrderCartInfoDO> movedItem = new AtomicReference<>();
        AtomicInteger orderReads = new AtomicInteger();

        when(tables.lockTables(anyList())).thenReturn(List.of(sourceTable, targetTable));
        when(tables.ensureBusinessSession(2L)).thenReturn(900L);
        when(operations.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(null);
        when(orders.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenAnswer(call -> switch (orderReads.getAndIncrement()) {
            case 0 -> List.of(source);
            case 1 -> List.of();
            case 2 -> List.of(source);
            default -> createdOrder.get() == null ? List.of() : List.of(createdOrder.get());
        });
        when(items.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(beer, snack));
        when(batches.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(sourceBatch));
        when(production.selectOne(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class), any())).thenReturn(progress);
        when(orders.insert(any(StoreOrderDO.class))).thenAnswer(call -> {
            StoreOrderDO created = call.getArgument(0); created.setId(30L); createdOrder.set(created); return 1;
        });
        when(batches.insert(any(DineOrderBatchDO.class))).thenAnswer(call -> {
            call.<DineOrderBatchDO>getArgument(0).setId(301L); return 1;
        });
        when(items.insert(any(StoreOrderCartInfoDO.class))).thenAnswer(call -> {
            StoreOrderCartInfoDO moved = call.getArgument(0); moved.setId(300L); movedItem.set(moved); return 1;
        });

        var allocation = new TableOperationReqVO.Allocation();
        allocation.setItemId(100L); allocation.setQuantity(1); allocation.setServedQuantity(1);
        var req = new TableOperationReqVO();
        req.setAction("SPLIT"); req.setSourceTableId(1L); req.setTargetTableId(2L); req.setOrderId(10L);
        req.setItemAllocations(List.of(allocation)); req.setExpectedVersions(Map.of(10L, 3));
        req.setRequestId("split-a01-b02"); req.setReason("客人分桌");

        assertEquals(30L, service.operateV2(req, 9L));
        assertNotNull(createdOrder.get());
        assertEquals(900L, createdOrder.get().getTableSessionId());
        assertEquals(2L, createdOrder.get().getTableId());
        assertNotNull(movedItem.get());
        assertEquals(1, movedItem.get().getNumber());
        assertEquals(100L, movedItem.get().getSplitSourceItemId());
        assertEquals(30L, movedItem.get().getOid());
        assertEquals(301L, movedItem.get().getBatchId());
        verify(productionTransfer).split(source, beer, movedItem.get(), 1);
        verify(accounting).copy(100L, 300L);
        verify(batchOrders).refresh(10L, 9L);
        verify(batchOrders).refresh(30L, 9L);
    }

    @Test
    void operateV2_shouldRejectStaleOrderVersionsBeforeMutation() {
        TableRuntimeApi tables = mock(TableRuntimeApi.class);
        StoreOrderMapper orders = mock(StoreOrderMapper.class);
        TableOperationMapper operations = mock(TableOperationMapper.class);
        var service = new TableOperationService(tables, orders, mock(StoreOrderCartInfoMapper.class), operations,
                mock(DineOrderService.class), mock(DineItemSnapshotService.class),
                mock(DineProductionTransferService.class), mock(CustomerAttributionService.class));
        var a01 = new TableRuntimeApi.TableState(1L, 1L, "A01", 2, 10L, LocalDateTime.now());
        var b02 = new TableRuntimeApi.TableState(2L, 1L, "B02", 2, 20L, LocalDateTime.now());
        var source = StoreOrderDO.builder().id(10L).dineType(1).dineModel(2).paid(0)
                .orderState(20).stateVersion(3).tableId(1L).build();
        var target = StoreOrderDO.builder().id(20L).dineType(1).dineModel(2).paid(0)
                .orderState(20).stateVersion(4).tableId(2L).build();
        when(tables.lockTables(anyList())).thenReturn(List.of(a01, b02));
        when(operations.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(null);
        when(orders.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(source), List.of(target), List.of(source), List.of(target));
        var req = new TableOperationReqVO();
        req.setAction("MERGE"); req.setSourceTableId(1L); req.setTargetTableId(2L);
        req.setExpectedVersions(Map.of(10L, 3, 20L, 4)); req.setRequestId("stale-version"); req.setReason("客人并桌");

        assertThrows(ServiceException.class, () -> service.operate(req, 9L));
        req.setExpectedVersions(Map.of(10L, 2, 20L, 4));
        assertThrows(ServiceException.class, () -> service.operateV2(req, 9L));
        verify(orders, never()).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        verify(operations, never()).insert(any());
    }
}
