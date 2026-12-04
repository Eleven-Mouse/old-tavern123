package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.service.accounting.DineItemSnapshotService;
import co.yixiang.yshop.module.order.service.accounting.DineProductionTransferService;
import co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService;

import cn.hutool.core.util.IdUtil;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.util.json.JsonUtils;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.TableOperationReqVO;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.TableMergeReleaseReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.*;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineServingEventDO;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO;
import co.yixiang.yshop.module.order.dal.mysql.production.*;
import co.yixiang.yshop.module.order.dal.mysql.accounting.DineProductionEventMapper;
import co.yixiang.yshop.module.member.api.benefit.MemberBatchGiftApi;
import co.yixiang.yshop.module.member.api.benefit.MemberDrinkBenefitApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/** 桌台迁移以全部未结订单为事实源，currentOrderId只用于展示。 */
@Service
@RequiredArgsConstructor
public class TableOperationService {
    private final TableRuntimeApi tables;
    private final StoreOrderMapper orders;
    private final StoreOrderCartInfoMapper items;
    private final TableOperationMapper operations;
    private final DineOrderService dineOrders;
    private final DineItemSnapshotService accounting;
    private final DineProductionTransferService productionTransfer;
    private final CustomerAttributionService attribution;
    @jakarta.annotation.Resource private KitchenPrintTaskService kitchenPrintTasks;
    @jakarta.annotation.Resource private DineBatchService batchOrders;
    @jakarta.annotation.Resource private DineOrderBatchMapper batches;
    @jakarta.annotation.Resource private DineProductionMapper production;
    @jakarta.annotation.Resource private DineProductionEventMapper productionEvents;
    @jakarta.annotation.Resource private DineServingEventMapper servingEvents;
    @jakarta.annotation.Resource private KitchenPrintTaskMapper printTasks;
    @jakarta.annotation.Resource private MemberBatchGiftApi batchGifts;
    @jakarta.annotation.Resource private MemberDrinkBenefitApi drinkBenefits;
    @jakarta.annotation.Resource private co.yixiang.yshop.module.store.api.table.TableBillContextApi billContexts;

    @Transactional(rollbackFor = Exception.class)
    public void clear(co.yixiang.yshop.module.order.controller.app.staff.StaffTableOperationController.ClearRequest req, Long operatorId) {
        tables.lockTableGroup(req.tableId());
        String payload = JsonUtils.toJsonString(req);
        TableOperationDO previous = operations.selectOne(new LambdaQueryWrapper<TableOperationDO>()
                .eq(TableOperationDO::getRequestId, req.requestId()).last("FOR UPDATE"));
        if (previous != null) {
            if (!Objects.equals(previous.getOperatorId(), operatorId) || !payload.equals(previous.getRequestData()))
                throw invalid("请求编号已用于其他操作");
            return;
        }
        var context = billContexts.current(req.tableId());
        if (!Objects.equals(context.tableId(), req.tableId())) throw invalid("请在主桌完成清台");
        if (!Objects.equals(context.sessionId(), req.expectedSessionId())) throw invalid("桌台已重新开台，请刷新后重试");
        if (!activeOrders(req.tableId()).isEmpty()) throw invalid("桌台存在未结订单，无法清台");
        var before = tables.lockTables(List.of(req.tableId())).get(0);
        tables.refresh(req.tableId(), true);
        var log = new TableOperationDO(); log.setRequestId(req.requestId()); log.setOperatorId(operatorId);
        log.setRequestData(payload); log.setAction("CLEAR"); log.setSourceTableId(req.tableId()); log.setTargetTableId(req.tableId()); log.setReason("员工清台");
        log.setBeforeData(JsonUtils.toJsonString(before)); log.setAfterData(JsonUtils.toJsonString(tables.lockTables(List.of(req.tableId())).get(0)));
        operations.insert(log);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> preview(Long tableId) {
        TableRuntimeApi.TableState table = tables.lockTables(List.of(tableId)).get(0);
        List<StoreOrderDO> active = activeOrders(tableId);
        List<Map<String, Object>> details = new ArrayList<>();
        for (StoreOrderDO order : active) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", order.getId()); data.put("orderId", order.getOrderId());
            data.put("stateVersion", order.getStateVersion()); data.put("orderState", order.getOrderState());
            data.put("totalPrice", order.getTotalPrice()); data.put("payPrice", order.getPayPrice());
            data.put("tableSessionId", order.getTableSessionId()); data.put("items", orderItems(order.getId()));
            details.add(data);
        }
        return Map.of("table", table, "orders", details);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> previewV2(Long tableId) {
        TableRuntimeApi.TableState table = tables.lockTables(List.of(tableId)).get(0);
        return snapshot(table, activeOrders(tableId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> staffPreview(Long tableId) {
        var result = new LinkedHashMap<>(previewV2(tableId));
        result.put("businessSessionId", billContexts.current(tableId).sessionId());
        return result;
    }

    private List<StoreOrderDO> activeOrders(Long tableId) {
        return orders.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getTableId, tableId).eq(StoreOrderDO::getDineType, 1)
                .between(StoreOrderDO::getOrderState, 10, 60).orderByAsc(StoreOrderDO::getId));
    }

    private List<StoreOrderCartInfoDO> orderItems(Long orderId) {
        return items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                .eq(StoreOrderCartInfoDO::getOid, orderId).gt(StoreOrderCartInfoDO::getNumber, 0)
                .orderByAsc(StoreOrderCartInfoDO::getId));
    }

    private Map<String, Object> snapshot(TableRuntimeApi.TableState table, List<StoreOrderDO> active) {
        List<Map<String, Object>> details = new ArrayList<>();
        for (StoreOrderDO order : active) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", order.getId()); data.put("orderId", order.getOrderId());
            data.put("stateVersion", order.getStateVersion()); data.put("orderState", order.getOrderState());
            data.put("totalPrice", order.getTotalPrice()); data.put("payPrice", order.getPayPrice());
            data.put("tableSessionId", order.getTableSessionId());
            List<Map<String, Object>> projected = new ArrayList<>();
            for (StoreOrderCartInfoDO item : orderItems(order.getId())) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", item.getId()); row.put("batchId", item.getBatchId()); row.put("title", item.getTitle());
                row.put("spec", item.getSpec()); row.put("number", item.getNumber()); row.put("price", item.getPrice());
                DineProductionDO progress = production == null ? null : production.selectOne(DineProductionDO::getItemId, item.getId());
                row.put("making", progress == null || progress.getMaking() == null ? 0 : progress.getMaking());
                row.put("ready", progress == null || progress.getReady() == null ? 0 : progress.getReady());
                row.put("served", progress == null || progress.getServed() == null ? 0 : progress.getServed());
                projected.add(row);
            }
            data.put("items", projected);
            details.add(data);
        }
        return Map.of("table", table, "orders", details);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long operate(TableOperationReqVO req, Long operatorId) {
        return operate(req, operatorId, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long operateV2(TableOperationReqVO req, Long operatorId) {
        return operate(req, operatorId, true);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long mergeAndRelease(TableMergeReleaseReqVO req, Long operatorId) {
        if (!"MERGE".equals(req.getAction())) throw invalid("该接口仅支持并桌");
        return operate(req, operatorId, true, true);
    }

    private Long operate(TableOperationReqVO req, Long operatorId, boolean batchModelAllowed) {
        return operate(req, operatorId, batchModelAllowed, false);
    }

    private Long operate(TableOperationReqVO req, Long operatorId, boolean batchModelAllowed, boolean releaseSource) {
        if (req.getSourceTableId().equals(req.getTargetTableId())) throw invalid("不能操作同一张桌");
        List<TableRuntimeApi.TableState> locked = tables.lockTables(List.of(req.getSourceTableId(), req.getTargetTableId()));
        TableRuntimeApi.TableState source = locked.stream().filter(t -> t.id().equals(req.getSourceTableId())).findFirst().orElseThrow();
        TableRuntimeApi.TableState target = locked.stream().filter(t -> t.id().equals(req.getTargetTableId())).findFirst().orElseThrow();
        if (!Objects.equals(source.shopId(), target.shopId())) throw invalid("不能跨门店操作桌台");
        String requestData = JsonUtils.toJsonString(req);
        TableOperationDO previous = operations.selectOne(new LambdaQueryWrapper<TableOperationDO>()
                .eq(TableOperationDO::getRequestId, req.getRequestId()).last("FOR UPDATE"));
        if (previous != null) {
            if (!Objects.equals(previous.getOperatorId(), operatorId) || !previous.getRequestData().equals(requestData)
                    || releaseSource != "MERGE_RELEASE".equals(previous.getAction()))
                throw invalid("请求编号已用于另一操作，请刷新后重试");
            return previous.getResultOrderId();
        }
        TableMergeReleaseReqVO release = releaseSource ? (TableMergeReleaseReqVO) req : null;
        List<StoreOrderDO> lockedOrders = null;
        if (release != null) {
            tables.requireIndependentSession(source.id(), release.getExpectedSourceSessionId());
            tables.requireIndependentSession(target.id(), release.getExpectedTargetSessionId());
            // 与制作、上桌、结账共用订单行锁；读锁内最新版本后再做迁移。
            lockedOrders = orders.selectList(new LambdaQueryWrapper<StoreOrderDO>().in(StoreOrderDO::getTableId, List.of(source.id(), target.id()))
                    .eq(StoreOrderDO::getDineType, 1).between(StoreOrderDO::getOrderState, 10, 60)
                    .orderByAsc(StoreOrderDO::getId).last("FOR UPDATE"));
        }
        List<StoreOrderDO> sourceOrders = releaseSource ? lockedOrders.stream().filter(o -> source.id().equals(o.getTableId())).toList() : activeOrders(source.id());
        List<StoreOrderDO> targetOrders = releaseSource ? lockedOrders.stream().filter(o -> target.id().equals(o.getTableId())).toList() : activeOrders(target.id());
        if (java.util.stream.Stream.concat(sourceOrders.stream(), targetOrders.stream())
                .anyMatch(DineSettlementGuard::locked)) {
            throw invalid("订单正在结账，暂不能换桌、并桌或分桌");
        }
        if (!batchModelAllowed && !"CHANGE".equals(req.getAction())
                && java.util.stream.Stream.concat(sourceOrders.stream(), targetOrders.stream()).anyMatch(DineBatchService::enabled)) {
            throw invalid("主订单批次请使用新版并桌、分桌接口；换桌可继续使用原接口");
        }
        boolean merge = "MERGE".equals(req.getAction());
        List<StoreOrderDO> versioned = merge ? java.util.stream.Stream.concat(sourceOrders.stream(), targetOrders.stream()).toList() : sourceOrders;
        Map<Long, Integer> versions = versioned.stream().collect(Collectors.toMap(StoreOrderDO::getId, StoreOrderDO::getStateVersion));
        if (!versions.equals(req.getExpectedVersions())) throw invalid("订单已变化，请刷新桌台后重试");
        if (sourceOrders.isEmpty() && source.status() == 0) throw invalid("源桌为空台");
        if (!merge && (target.status() != 0 || !targetOrders.isEmpty())) throw invalid("目标桌必须为空台");
        if (merge && (sourceOrders.isEmpty() || targetOrders.isEmpty())) throw invalid("并桌双方必须有未结堂食订单");
        TableOperationDO log = new TableOperationDO();
        log.setRequestId(req.getRequestId()); log.setOperatorId(operatorId); log.setRequestData(requestData);
        log.setAction(releaseSource ? "MERGE_RELEASE" : req.getAction()); log.setSourceTableId(source.id()); log.setTargetTableId(target.id()); log.setReason(req.getReason());
        log.setBeforeData(JsonUtils.toJsonString(List.of(snapshot(source, sourceOrders), snapshot(target, targetOrders))));
        Long resultId;
        boolean sourceV2 = sourceOrders.stream().anyMatch(DineBatchService::enabled);
        boolean targetV2 = targetOrders.stream().anyMatch(DineBatchService::enabled);
        if ((sourceV2 && sourceOrders.stream().anyMatch(o -> !DineBatchService.enabled(o)))
                || (targetV2 && targetOrders.stream().anyMatch(o -> !DineBatchService.enabled(o)))) {
            throw invalid("新旧订单模型不能混合操作，请先结清当前账单");
        }
        if (merge && sourceV2 != targetV2) throw invalid("新旧订单模型不能并桌");
        if (releaseSource && (!sourceV2 || !targetV2)) throw invalid("释放原桌的并桌仅支持新版主订单");
        if (merge && sourceV2) {
            if (sourceOrders.size() != 1 || targetOrders.size() != 1) throw invalid("主订单数量异常，请先核对桌台");
            for (StoreOrderDO order : List.of(sourceOrders.get(0), targetOrders.get(0))) {
                if (releaseSource && (!Integer.valueOf(0).equals(order.getPaid()) || order.getOrderState() >= 60))
                    throw invalid("订单已支付或已进入待结账，不能并桌");
                if (releaseSource && (order.getTotalNum() == null || order.getTotalNum() <= 0)) throw invalid("订单数量异常，请先核对");
                if (releaseSource && (amount(order.getVoucherAmount()).signum() != 0 || amount(order.getUseIntegral()).signum() != 0))
                    throw invalid("存在历史券抵扣或积分记录，请先由收银核对");
            }
            if (releaseSource && (!Objects.equals(sourceOrders.get(0).getTableSessionId(), release.getExpectedSourceSessionId())
                    || !Objects.equals(targetOrders.get(0).getTableSessionId(), release.getExpectedTargetSessionId())))
                throw invalid("订单营业会话不一致，请刷新后重试");
            resultId = mergeV2(sourceOrders.get(0), targetOrders.get(0), source, target, operatorId, req.getReason(), release);
        } else if ("SPLIT".equals(req.getAction()) && sourceV2) {
            if (sourceOrders.size() != 1 || !sourceOrders.get(0).getId().equals(req.getOrderId()))
                throw invalid("请选择源桌当前主订单");
            resultId = splitV2(sourceOrders.get(0), target, req.getItemAllocations(), operatorId, req.getRequestId());
        } else if ("SPLIT".equals(req.getAction())) {
            StoreOrderDO order = sourceOrders.stream().filter(o -> o.getId().equals(req.getOrderId())).findFirst()
                    .orElseThrow(() -> invalid("请选择源桌的未结订单"));
            resultId = split(order, target, req.getItemAllocations(), operatorId);
        } else {
            if (!merge && sourceOrders.isEmpty()) throw invalid("当前桌暂无订单，请清台后在目标桌重新开台");
            for (StoreOrderDO order : sourceOrders) {
                orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, order.getId())
                        .set(StoreOrderDO::getTableId, target.id()).set(StoreOrderDO::getTableCode, target.tableCode())
                        .set(StoreOrderDO::getStateVersion, order.getStateVersion() + 1));
                if (kitchenPrintTasks != null) kitchenPrintTasks.invalidateOrder(order.getId());
            }
            tables.transferSession(source.id(), target.id(), merge);
            resultId = merge ? targetOrders.get(0).getId() : sourceOrders.get(0).getId();
        }
        tables.refresh(source.id(), true); tables.refresh(target.id(), false);
        List<TableRuntimeApi.TableState> after = tables.lockTables(List.of(source.id(), target.id()));
        log.setAfterData(JsonUtils.toJsonString(after.stream().map(t -> snapshot(t, activeOrders(t.id()))).toList()));
        log.setResultOrderId(resultId); operations.insert(log);
        sourceOrders.forEach(o -> dineOrders.publishOrderSync(o.getId()));
        dineOrders.publishOrderSync(resultId);
        return resultId;
    }

    private Long mergeV2(StoreOrderDO source, StoreOrderDO target, TableRuntimeApi.TableState sourceTable,
                         TableRuntimeApi.TableState targetTable, Long operatorId, String reason,
                         TableMergeReleaseReqVO release) {
        List<DineOrderBatchDO> moving = batches.selectList(new LambdaQueryWrapper<DineOrderBatchDO>()
                .eq(DineOrderBatchDO::getOrderId, source.getId()).orderByAsc(DineOrderBatchDO::getBatchNo));
        int nextBatchNo = release == null
                ? Math.toIntExact(batches.selectCount(new LambdaQueryWrapper<DineOrderBatchDO>()
                    .eq(DineOrderBatchDO::getOrderId, target.getId())))
                : batches.selectList(new LambdaQueryWrapper<DineOrderBatchDO>()
                    .eq(DineOrderBatchDO::getOrderId, target.getId())).stream()
                    .mapToInt(DineOrderBatchDO::getBatchNo).max().orElse(-1) + 1;
        for (DineOrderBatchDO batch : moving) {
            batch.setOrderId(target.getId()); batch.setBatchNo(nextBatchNo++); batch.setTableId(targetTable.id());
            batches.updateById(batch);
            printTasks.update(null, new LambdaUpdateWrapper<KitchenPrintTaskDO>()
                    .eq(KitchenPrintTaskDO::getBatchId, batch.getId())
                    .set(KitchenPrintTaskDO::getOrderId, target.getId()));
            if (kitchenPrintTasks != null) kitchenPrintTasks.invalidateBatch(batch.getId());
        }
        items.update(null, new LambdaUpdateWrapper<StoreOrderCartInfoDO>()
                .eq(StoreOrderCartInfoDO::getOid, source.getId())
                .set(StoreOrderCartInfoDO::getOid, target.getId())
                .set(StoreOrderCartInfoDO::getOrderId, target.getOrderId()));
        production.update(null, new LambdaUpdateWrapper<DineProductionDO>()
                .eq(DineProductionDO::getOrderId, source.getId()).set(DineProductionDO::getOrderId, target.getId()));
        productionEvents.update(null, new LambdaUpdateWrapper<DineProductionEventDO>()
                .eq(DineProductionEventDO::getOrderId, source.getId()).set(DineProductionEventDO::getOrderId, target.getId()));
        servingEvents.update(null, new LambdaUpdateWrapper<DineServingEventDO>()
                .eq(DineServingEventDO::getOrderId, source.getId()).set(DineServingEventDO::getOrderId, target.getId()));
        batchGifts.reassignOrder(source.getId(), target.getId());
        drinkBenefits.reassignOrder(source.getId(), target.getId());
        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        int changed = orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, source.getId()).eq(StoreOrderDO::getStateVersion, source.getStateVersion())
                .between(StoreOrderDO::getOrderState, 10, 59).eq(StoreOrderDO::getPaid, 0)
                .set(StoreOrderDO::getMergedIntoOrderId, target.getId()).set(StoreOrderDO::getOrderState, -30)
                .set(StoreOrderDO::getTotalNum, 0).set(StoreOrderDO::getTotalPrice, zero)
                .set(StoreOrderDO::getPayPrice, zero).set(StoreOrderDO::getPayableAmount, zero)
                .set(StoreOrderDO::getDeductionPrice, zero).set(StoreOrderDO::getCouponPrice, zero)
                .set(StoreOrderDO::getGiftAmount, zero).set(StoreOrderDO::getVoucherAmount, zero)
                .set(StoreOrderDO::getStateVersion, source.getStateVersion() + 1));
        if (changed != 1) throw invalid("源主订单已变化，请刷新后重试");
        batchOrders.refresh(target.getId(), operatorId);
        if (release == null) {
            tables.transferSession(sourceTable.id(), targetTable.id(), true);
        } else {
            StoreOrderDO merged = orders.selectById(target.getId());
            requireMergeConserved(source, target, merged);
            orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, target.getId())
                    .set(StoreOrderDO::getPayableAmount, merged.getPayPrice()));
            tables.releaseMergedSource(sourceTable.id(), targetTable.id(), release.getExpectedSourceSessionId(), release.getExpectedTargetSessionId());
        }
        tables.refresh(targetTable.id(), false);
        tables.refresh(sourceTable.id(), false);
        return target.getId();
    }

    private void requireMergeConserved(StoreOrderDO source, StoreOrderDO target, StoreOrderDO merged) {
        if (merged == null || !Objects.equals(merged.getTotalNum(), source.getTotalNum() + target.getTotalNum()))
            throw invalid("并桌商品数量不一致，已取消操作，请先核对");
        List<BigDecimal> before = List.of(amount(source.getTotalPrice()).add(amount(target.getTotalPrice())),
                amount(source.getPayPrice()).add(amount(target.getPayPrice())),
                amount(source.getDeductionPrice()).add(amount(target.getDeductionPrice())),
                amount(source.getCouponPrice()).add(amount(target.getCouponPrice())),
                amount(source.getGiftAmount()).add(amount(target.getGiftAmount())));
        List<BigDecimal> after = List.of(amount(merged.getTotalPrice()), amount(merged.getPayPrice()),
                amount(merged.getDeductionPrice()), amount(merged.getCouponPrice()), amount(merged.getGiftAmount()));
        for (int i = 0; i < before.size(); i++) {
            if (before.get(i).compareTo(after.get(i)) != 0) throw invalid("并桌金额或优惠不一致，已取消操作，请先核对");
        }
    }

    private BigDecimal amount(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }

    private Long splitV2(StoreOrderDO source, TableRuntimeApi.TableState target,
                         List<TableOperationReqVO.Allocation> allocations, Long operatorId, String requestId) {
        List<StoreOrderCartInfoDO> original = orderItems(source.getId());
        if (allocations == null || allocations.isEmpty()) throw invalid("请选择分出的商品数量");
        Map<Long, StoreOrderCartInfoDO> byId = original.stream()
                .collect(Collectors.toMap(StoreOrderCartInfoDO::getId, x -> x));
        Map<Long, TableOperationReqVO.Allocation> selected = new LinkedHashMap<>();
        int moved = 0;
        for (TableOperationReqVO.Allocation allocation : allocations) {
            StoreOrderCartInfoDO item = byId.get(allocation.getItemId());
            if (item == null || allocation.getQuantity() == null || allocation.getQuantity() <= 0
                    || allocation.getQuantity() > item.getNumber() || selected.putIfAbsent(item.getId(), allocation) != null)
                throw invalid("分桌明细重复、不属于该订单或数量超限");
            if (allocation.getServedQuantity() == null || allocation.getServedQuantity() < 0
                    || allocation.getServedQuantity() > allocation.getQuantity())
                throw invalid("请逐项确认分出商品中的已上桌数量");
            DineProductionDO progress = production.selectOne(DineProductionDO::getItemId, item.getId());
            int served = progress == null || progress.getServed() == null ? 0 : progress.getServed();
            if (allocation.getServedQuantity() > served) throw invalid("分出的已上桌数量超过当前记录，请刷新后重试");
            if (allocation.getQuantity().equals(item.getNumber()) && allocation.getServedQuantity() != served)
                throw invalid("整条商品分出时，必须确认当前全部已上桌数量的实际归属");
            if (allocation.getQuantity() < item.getNumber() && drinkBenefits.hasUsage(source.getId(), item.getId()))
                throw invalid("会员赠饮须整条归属一张桌，不能拆分数量");
            moved += allocation.getQuantity();
        }
        int total = original.stream().mapToInt(StoreOrderCartInfoDO::getNumber).sum();
        if (moved >= total) throw invalid("源桌至少保留一份商品，整单迁移请使用换桌");
        List<DineOrderBatchDO> sourceBatches = batches.selectList(new LambdaQueryWrapper<DineOrderBatchDO>()
                .eq(DineOrderBatchDO::getOrderId, source.getId()).orderByAsc(DineOrderBatchDO::getBatchNo));
        for (DineOrderBatchDO batch : sourceBatches) {
            if (positive(batch.getCouponAmount()) || positive(batch.getGiftAmount()) || positive(batch.getManualDiscount()))
                throw invalid("当前批次已有结算权益记录，请先由收银核对");
        }
        StoreOrderDO created = createSplitOrder(source, target);
        int nextBatchNo = 0;
        Map<Long, DineOrderBatchDO> targetBatches = new HashMap<>();
        for (DineOrderBatchDO batch : sourceBatches) {
            List<StoreOrderCartInfoDO> batchItems = original.stream()
                    .filter(item -> Objects.equals(item.getBatchId(), batch.getId())).toList();
            if (batchItems.stream().noneMatch(item -> selected.containsKey(item.getId()))) continue;
            boolean wholeBatch = !batchItems.isEmpty() && batchItems.stream().allMatch(item -> {
                TableOperationReqVO.Allocation allocation = selected.get(item.getId());
                return allocation != null && allocation.getQuantity().equals(item.getNumber());
            });
            DineOrderBatchDO targetBatch;
            if (wholeBatch) {
                targetBatch = batch; targetBatch.setOrderId(created.getId()); targetBatch.setTableId(target.id());
                targetBatch.setBatchNo(nextBatchNo++); batches.updateById(targetBatch);
                printTasks.update(null, new LambdaUpdateWrapper<KitchenPrintTaskDO>()
                        .eq(KitchenPrintTaskDO::getBatchId, batch.getId())
                        .set(KitchenPrintTaskDO::getOrderId, created.getId()));
            } else {
                targetBatch = new DineOrderBatchDO(); BeanUtils.copyProperties(batch, targetBatch);
                targetBatch.setId(null); targetBatch.setOrderId(created.getId()); targetBatch.setTableId(target.id());
                targetBatch.setBatchNo(nextBatchNo++); targetBatch.setRequestId(IdUtil.fastSimpleUUID());
                targetBatch.setRequestHash(cn.hutool.crypto.digest.DigestUtil.sha256Hex(requestId + ":" + batch.getId()));
                targetBatch.setSubmittedItems(null); targetBatch.setOriginalAmount(BigDecimal.ZERO);
                targetBatch.setCouponId(null); targetBatch.setCouponAmount(BigDecimal.ZERO); targetBatch.setGiftAmount(BigDecimal.ZERO);
                targetBatch.setManualDiscount(BigDecimal.ZERO); targetBatch.setPayableAmount(BigDecimal.ZERO);
                batches.insert(targetBatch);
            }
            targetBatches.put(batch.getId(), targetBatch);
            if (kitchenPrintTasks != null) kitchenPrintTasks.invalidateBatch(batch.getId());
        }
        for (TableOperationReqVO.Allocation allocation : selected.values()) {
            StoreOrderCartInfoDO item = byId.get(allocation.getItemId());
            DineOrderBatchDO targetBatch = targetBatches.get(item.getBatchId());
            moveSplitItem(source, created, item, targetBatch, allocation);
        }
        batchOrders.refresh(source.getId(), operatorId);
        batchOrders.refresh(created.getId(), operatorId);
        return created.getId();
    }

    private StoreOrderDO createSplitOrder(StoreOrderDO source, TableRuntimeApi.TableState target) {
        StoreOrderDO created = new StoreOrderDO(); BeanUtils.copyProperties(source, created);
        created.setId(null); created.setOrderId(IdUtil.getSnowflakeNextIdStr()); created.setUnique(IdUtil.fastSimpleUUID());
        created.setCreateTime(null); created.setUpdateTime(null); created.setCreator(null); created.setUpdater(null);
        created.setTableId(target.id()); created.setTableCode(target.tableCode());
        created.setTableSessionId(tables.ensureBusinessSession(target.id()));
        created.setMergedIntoOrderId(null); created.setTotalNum(0); created.setTotalPrice(BigDecimal.ZERO);
        created.setPayPrice(BigDecimal.ZERO); created.setPayableAmount(BigDecimal.ZERO); created.setDeductionPrice(BigDecimal.ZERO);
        created.setCouponPrice(BigDecimal.ZERO); created.setGiftAmount(BigDecimal.ZERO); created.setVoucherAmount(BigDecimal.ZERO);
        created.setCouponId(0); created.setUseIntegral(BigDecimal.ZERO);
        created.setOrderState(10); created.setStateVersion(0); created.setCartId(""); created.setNumberId(null);
        created.setCost(BigDecimal.ZERO); created.setGainIntegral(BigDecimal.ZERO);
        orders.insert(created);
        attribution.copyForSplit(source.getId(), created.getId());
        return created;
    }

    private void moveSplitItem(StoreOrderDO source, StoreOrderDO target, StoreOrderCartInfoDO item,
                               DineOrderBatchDO targetBatch, TableOperationReqVO.Allocation allocation) {
        int quantity = allocation.getQuantity(), servedQuantity = allocation.getServedQuantity();
        if (quantity == item.getNumber()) {
            items.update(null, new LambdaUpdateWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getId, item.getId())
                    .set(StoreOrderCartInfoDO::getOid, target.getId()).set(StoreOrderCartInfoDO::getOrderId, target.getOrderId())
                    .set(StoreOrderCartInfoDO::getBatchId, targetBatch.getId()));
            production.update(null, new LambdaUpdateWrapper<DineProductionDO>().eq(DineProductionDO::getItemId, item.getId())
                    .set(DineProductionDO::getOrderId, target.getId()));
            productionEvents.update(null, new LambdaUpdateWrapper<DineProductionEventDO>().eq(DineProductionEventDO::getItemId, item.getId())
                    .set(DineProductionEventDO::getOrderId, target.getId()));
            servingEvents.update(null, new LambdaUpdateWrapper<DineServingEventDO>().eq(DineServingEventDO::getItemId, item.getId())
                    .set(DineServingEventDO::getOrderId, target.getId()).set(DineServingEventDO::getBatchId, targetBatch.getId()));
            drinkBenefits.reassignItem(source.getId(), target.getId(), item.getBatchId(), targetBatch.getId(), item.getId(), item.getId());
            return;
        }
        StoreOrderCartInfoDO moved = new StoreOrderCartInfoDO(); BeanUtils.copyProperties(item, moved);
        moved.setId(null); moved.setOid(target.getId()); moved.setOrderId(target.getOrderId()); moved.setBatchId(targetBatch.getId());
        moved.setSplitSourceItemId(item.getId()); moved.setNumber(quantity); moved.setUnique(IdUtil.fastSimpleUUID());
        moved.setServedTime(servedQuantity == quantity ? item.getServedTime() : null); items.insert(moved);
        accounting.copy(item.getId(), moved.getId());
        productionTransfer.split(source, item, moved, servedQuantity);
        DineProductionDO current = production.selectOne(DineProductionDO::getItemId, item.getId());
        int remaining = item.getNumber() - quantity;
        int remainingServed = current == null || current.getServed() == null ? 0 : current.getServed();
        items.update(null, new LambdaUpdateWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getId, item.getId())
                .set(StoreOrderCartInfoDO::getNumber, remaining)
                .set(remainingServed < remaining, StoreOrderCartInfoDO::getServedTime, null));
    }

    private boolean positive(BigDecimal value) { return value != null && value.signum() > 0; }

    private Long split(StoreOrderDO source, TableRuntimeApi.TableState target, List<TableOperationReqVO.Allocation> allocations, Long operatorId) {
        List<StoreOrderCartInfoDO> original = orderItems(source.getId());
        SplitPlan plan = planSplit(source, original, allocations);
        StoreOrderDO created = new StoreOrderDO();
        BeanUtils.copyProperties(source, created);
        created.setId(null); created.setOrderId(IdUtil.getSnowflakeNextIdStr()); created.setUnique(IdUtil.fastSimpleUUID());
        created.setCreateTime(null); created.setUpdateTime(null); created.setCreator(null); created.setUpdater(null);
        created.setTableId(target.id()); created.setTableCode(target.tableCode()); created.setTableSessionId(null);
        created.setTotalNum(plan.quantity()); created.setTotalPrice(plan.amount()); created.setPayPrice(plan.amount());
        created.setPayableAmount(plan.amount()); created.setStateVersion(0); created.setCartId(""); created.setNumberId(null);
        created.setCost(BigDecimal.ZERO); created.setGainIntegral(BigDecimal.ZERO);
        orders.insert(created);
        attribution.copyForSplit(source.getId(), created.getId());
        for (StoreOrderCartInfoDO item : original) {
            int quantity = plan.quantities().getOrDefault(item.getId(), 0);
            if (quantity == 0) continue;
            StoreOrderCartInfoDO moved = new StoreOrderCartInfoDO();
            BeanUtils.copyProperties(item, moved);
            moved.setId(null); moved.setOid(created.getId()); moved.setOrderId(created.getOrderId());
            moved.setNumber(quantity); moved.setUnique(IdUtil.fastSimpleUUID());
            items.insert(moved);
            accounting.copy(item.getId(),moved.getId());
            productionTransfer.split(source, item, moved);
            items.update(null, new LambdaUpdateWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getId, item.getId())
                    .set(StoreOrderCartInfoDO::getNumber, item.getNumber() - quantity));
        }
        orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, source.getId())
                .set(StoreOrderDO::getTotalNum, source.getTotalNum() - plan.quantity())
                .set(StoreOrderDO::getTotalPrice, source.getTotalPrice().subtract(plan.amount()))
                .set(StoreOrderDO::getPayPrice, source.getPayPrice().subtract(plan.amount()))
                .set(StoreOrderDO::getPayableAmount, source.getPayPrice().subtract(plan.amount()))
                .set(StoreOrderDO::getStateVersion, source.getStateVersion() + 1));
        finishReadySplit(source.getId(), operatorId);
        finishReadySplit(created.getId(), operatorId);
        return created.getId();
    }

    private void finishReadySplit(Long orderId, Long operatorId) {
        var order = orders.selectById(orderId);
        if (Integer.valueOf(30).equals(order.getOrderState()) && productionTransfer.allReady(order)) {
            var req = new co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO();
            req.setTargetState(40); req.setExpectedVersion(order.getStateVersion()); req.setRequestId(IdUtil.fastSimpleUUID());
            dineOrders.advanceState(orderId, operatorId, req);
        }
    }

    /** 纯计算校验便于直接验证数量、金额守恒，不触发库存或销售统计。 */
    static SplitPlan planSplit(StoreOrderDO order, List<StoreOrderCartInfoDO> items, List<TableOperationReqVO.Allocation> allocations) {
        if (!Integer.valueOf(0).equals(order.getPaid()) || order.getOrderState() == null
                || order.getOrderState() < 10 || order.getOrderState() > 60) throw invalid("已支付或已结束的订单不能分桌");
        for (BigDecimal discount : Arrays.asList(order.getVoucherAmount(), order.getGiftAmount(), order.getCouponPrice(),
                order.getDeductionPrice(), order.getUseIntegral())) {
            if (discount != null && discount.signum() != 0) throw invalid("请先撤销优惠，再进行分桌");
        }
        if (allocations == null || allocations.isEmpty()) throw invalid("请选择分出的菜品数量");
        Map<Long, StoreOrderCartInfoDO> byId = items.stream().collect(Collectors.toMap(StoreOrderCartInfoDO::getId, i -> i));
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        int count = 0;
        BigDecimal amount = BigDecimal.ZERO;
        for (TableOperationReqVO.Allocation a : allocations) {
            StoreOrderCartInfoDO item = byId.get(a.getItemId());
            if (item == null || a.getQuantity() == null || a.getQuantity() <= 0 || a.getQuantity() > item.getNumber()
                    || quantities.putIfAbsent(a.getItemId(), a.getQuantity()) != null) throw invalid("分桌明细重复、不属于该订单或数量超限");
            count += a.getQuantity(); amount = amount.add(item.getPrice().multiply(BigDecimal.valueOf(a.getQuantity())));
        }
        int total = items.stream().mapToInt(StoreOrderCartInfoDO::getNumber).sum();
        BigDecimal totalAmount = items.stream().map(i -> i.getPrice().multiply(BigDecimal.valueOf(i.getNumber())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (count >= total) throw invalid("原订单至少保留一份菜品，整单迁移请使用换桌");
        if (!Objects.equals(order.getTotalNum(), total) || totalAmount.compareTo(order.getTotalPrice()) != 0
                || totalAmount.compareTo(order.getPayPrice()) != 0) throw invalid("订单金额或数量与明细不一致，请先核对订单");
        return new SplitPlan(quantities, count, amount);
    }

    record SplitPlan(Map<Long, Integer> quantities, int quantity, BigDecimal amount) {}
    private static ServiceException invalid(String message) { return new ServiceException(400, message); }
}
