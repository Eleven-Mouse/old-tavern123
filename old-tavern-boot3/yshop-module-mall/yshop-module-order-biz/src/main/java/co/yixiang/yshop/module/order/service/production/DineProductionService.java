package co.yixiang.yshop.module.order.service.production;

import co.yixiang.yshop.module.order.service.accounting.DineProductionEventService;

import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.controller.app.production.ProductionRequest;
import co.yixiang.yshop.module.order.controller.app.production.ServingRequest;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineServingEventDO;
import co.yixiang.yshop.module.order.dal.mysql.production.DineServingEventMapper;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.*;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.dal.mysql.production.DineProductionMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorderstatus.StoreOrderStatusMapper;
import co.yixiang.yshop.module.order.service.dineorder.DineOrderService;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DineProductionService {
    private final StoreOrderMapper orders;
    private final StoreOrderCartInfoMapper items;
    private final DineProductionMapper production;
    private final StoreOrderStatusMapper logs;
    private final TableRuntimeApi tables;
    private final DineOrderService dine;
    private final ObjectMapper json;
    private final PermissionApi permissions;
    private final DineProductionEventService outputEvents;
    @jakarta.annotation.Resource private co.yixiang.yshop.module.order.service.dineorder.DineBatchService batches;
    @jakarta.annotation.Resource private DineServingEventMapper servingEvents;

    @Transactional(readOnly = true)
    public List<Map<String, Object>> progress(Long orderId) {
        StoreOrderDO order = requireOrder(orderId);
        Map<Long, DineProductionDO> rows = rows(orderId);
        boolean canProduce = permissions.hasAnyPermissions(SecurityFrameworkUtils.getLoginUserId(), "order:dine-order:production");
        return items(orderId).stream().map(item -> {
            ProductionCounts count = !co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order) && order.getOrderState() >= 40 ? ProductionCounts.of(item.getNumber(), 0, item.getNumber())
                    : counts(order, item, rows.get(item.getId()));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("itemId", item.getId()); result.put("pending", count.pending());
            result.put("making", count.making()); result.put("ready", count.ready());
            DineProductionDO current = rows.get(item.getId());
            Integer served = current != null && Objects.equals(current.getProductId(), item.getProductId())
                    && Objects.equals(current.getSpec(), Objects.toString(item.getSpec(), "")) ? current.getServed() : null;
            result.put("served", served);
            result.put("waitingToServe", served != null && served >= 0 && served <= count.ready() ? count.ready() - served : null);
            result.put("stateVersion", order.getStateVersion());
            result.put("canProduce", canProduce);
            return result;
        }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void produceFromTablet(Long orderId, Long operator, Long deviceShopId, ProductionRequest req) {
        var user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())
                || !Objects.equals(user.getId(), operator)
                || !permissions.hasAnyPermissions(user.getId(), "order:dine-order:production")) {
            throw new ServiceException(403, "没有出品权限");
        }
        StoreOrderDO locator = orders.selectById(orderId);
        if (locator == null || !Integer.valueOf(1).equals(locator.getDineType()) || locator.getTableId() == null) {
            throw new ServiceException(404, "堂食订单不存在");
        }
        if (user.getShopId() != null && user.getShopId() > 0 && !user.getShopId().equals(locator.getShopId())) {
            throw new ServiceException(403, "不能操作其他门店的订单");
        }
        tables.lockTableGroup(locator.getTableId());
        StoreOrderDO order = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, orderId).last("FOR UPDATE"));
        if (order == null || !Objects.equals(locator.getTableId(), order.getTableId())
                || !Objects.equals(locator.getShopId(), order.getShopId())) conflict();
        if (deviceShopId == null || !deviceShopId.equals(order.getShopId())) {
            throw new ServiceException(403, "设备不能操作该订单");
        }
        StoreOrderStatusDO previous = logs.selectOne(new LambdaQueryWrapper<StoreOrderStatusDO>()
                .eq(StoreOrderStatusDO::getOid, orderId).eq(StoreOrderStatusDO::getChangeType, "PRODUCTION")
                .eq(StoreOrderStatusDO::getChangeMessage, req.getRequestId()).last("FOR UPDATE"));
        if (previous != null) {
            if (!Objects.equals(previous.getOperatorId(), operator) || !signature(req).equals(previous.getReason())) {
                throw new ServiceException(409, "请求编号已用于其他操作");
            }
            return;
        }
        if (order.getOrderState() < 10 || order.getOrderState() >= 70 || Integer.valueOf(1).equals(order.getPaid())
                || co.yixiang.yshop.module.order.service.dineorder.DineSettlementGuard.locked(order)) conflict();
        produceLocked(order, operator, req);
    }

    @Transactional(rollbackFor = Exception.class)
    public void produce(Long orderId, Long operator, ProductionRequest req) {
        StoreOrderDO order = lock(orderId);
        produceLocked(order, operator, req);
    }

    private void produceLocked(StoreOrderDO order, Long operator, ProductionRequest req) {
        Long orderId = order.getId();
        if (replayed(orderId, req.getRequestId(), req, operator)) return;
        if (!Objects.equals(order.getStateVersion(), req.getExpectedVersion())) conflict();
        if (!co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order) && order.getOrderState() != 20 && order.getOrderState() != 30) {
            throw new ServiceException(409, "订单尚未确认或已经出品，请刷新后重试");
        }
        initialize(order);
        StoreOrderCartInfoDO item = items.selectById(req.getItemId());
        if (item == null || !orderId.equals(item.getOid()) || item.getNumber() <= 0) {
            throw new ServiceException(400, "有效订单明细不存在");
        }
        if (co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order)) {
            var batch = batches.list(orderId).stream().filter(b -> Objects.equals(b.getId(), item.getBatchId())).findFirst().orElseThrow();
            if (batch.getState() < 20 || batch.getState() >= 50) throw new ServiceException(409, "请先确认该点单批次");
        }
        moveItem(order, item, operator, req);
        bump(order);
        audit(orderId, req.getRequestId(), req, operator);
        finishProgress(order, operator);
    }

    // 调用方已在同一事务内锁定桌组及全部订单，并校验整桌范围。
    void produceTableLocked(StoreOrderDO order, Long operator, List<ProductionRequest> changes) {
        initialize(order);
        for (ProductionRequest change : changes) {
            StoreOrderCartInfoDO item = items.selectById(change.getItemId());
            if (item == null || !Objects.equals(order.getId(), item.getOid())) conflict();
            moveItem(order, item, operator, change);
            audit(order.getId(), change.getRequestId(), change, operator);
        }
        bump(order);
        finishProgress(order, operator);
    }

    private void moveItem(StoreOrderDO order, StoreOrderCartInfoDO item, Long operator, ProductionRequest req) {
        DineProductionDO row = production.selectOne(DineProductionDO::getItemId, item.getId());
        ProductionCounts next = counts(order, item, row).move(req.getAction(), req.getQuantity());
        row.setMaking(next.making()); row.setReady(next.ready()); production.updateById(row);
        if ("READY".equals(req.getAction())) outputEvents.recordReady(order,item,operator,req.getQuantity(),req.getRequestId());
        if (next.ready() == item.getNumber()) {
            items.update(null, new LambdaUpdateWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getId, item.getId())
                    .set(StoreOrderCartInfoDO::getMakerId, operator).set(StoreOrderCartInfoDO::getMadeTime, LocalDateTime.now()));
        }
    }

    private void finishProgress(StoreOrderDO order, Long operator) {
        Long orderId = order.getId();
        if (co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order)) {
            batches.refresh(orderId, operator); dine.publishOrderSync(orderId); return;
        }
        if (order.getOrderState() == 20) advanceExisting(order, operator, 30);
        if (allReady(order)) advanceExisting(order, operator, 40);
        dine.publishOrderSync(orderId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void serve(Long orderId, Long operator, ServingRequest req) {
        StoreOrderDO locator = requireOrder(orderId);
        tables.lockTableGroup(locator.getTableId());
        StoreOrderDO order = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, orderId).last("FOR UPDATE"));
        if (order == null || !Objects.equals(locator.getTableId(), order.getTableId())
                || !Objects.equals(locator.getShopId(), order.getShopId())) conflict();
        if (servingReplay(orderId, operator, req)) return;
        if (!co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order)
                || order.getOrderState() < 10 || order.getOrderState() >= 60 || Integer.valueOf(1).equals(order.getPaid())
                || co.yixiang.yshop.module.order.service.dineorder.DineSettlementGuard.locked(order)
                || !Objects.equals(order.getStateVersion(), req.getExpectedVersion())) conflict();
        serveLine(orderId, operator, req);
        refreshAfterServing(orderId, operator);
    }

    void serveTableLocked(StoreOrderDO order, Long operator, List<ServingRequest> changes) {
        for (ServingRequest change : changes) serveLine(order.getId(), operator, change);
        refreshAfterServing(order.getId(), operator);
    }

    private void serveLine(Long orderId, Long operator, ServingRequest req) {
        StoreOrderCartInfoDO item = items.selectById(req.getItemId());
        if (item == null || !Objects.equals(item.getOid(), orderId) || item.getNumber() == null
                || item.getNumber() <= 0 || item.getBatchId() == null) throw new ServiceException(409, "有效商品明细不存在");
        var batch = batches.list(orderId).stream().filter(b -> Objects.equals(b.getId(), item.getBatchId())).findFirst()
                .orElseThrow(() -> new ServiceException(409, "批次不存在"));
        if (batch.getState() < 20 || batch.getState() >= 50) conflict();
        DineProductionDO row = production.selectOne(DineProductionDO::getItemId, item.getId());
        if (row == null || !Objects.equals(row.getOrderId(), orderId) || !Objects.equals(row.getProductId(), item.getProductId())
                || !Objects.equals(row.getSpec(), Objects.toString(item.getSpec(), "")) || row.getReady() == null
                || row.getReady() > item.getNumber()) throw new ServiceException(409, "制作记录待核对");
        ServingCounts next = ServingCounts.of(row.getReady(), row.getServed()).serve(req.getQuantity());
        row.setServed(next.served());
        production.updateById(row);
        LocalDateTime now = LocalDateTime.now();
        if (next.served() == item.getNumber()) {
            items.update(null, new LambdaUpdateWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getId, item.getId())
                    .set(StoreOrderCartInfoDO::getServedTime, now));
        }
        DineServingEventDO event = new DineServingEventDO();
        event.setOrderId(orderId); event.setBatchId(item.getBatchId()); event.setItemId(item.getId());
        event.setProductId(item.getProductId()); event.setSpec(Objects.toString(item.getSpec(), ""));
        event.setQuantity(req.getQuantity()); event.setOperatorId(operator); event.setRequestId(req.getRequestId());
        event.setRequestHash(signature(req)); event.setServedTime(now); servingEvents.insert(event);
    }

    private void refreshAfterServing(Long orderId, Long operator) {
        batches.refresh(orderId, operator);
        dine.publishOrderSync(orderId);
    }

    private boolean servingReplay(Long orderId, Long operator, ServingRequest req) {
        var previous = servingEvents.selectList(new LambdaQueryWrapper<DineServingEventDO>()
                .eq(DineServingEventDO::getOrderId, orderId).eq(DineServingEventDO::getRequestId, req.getRequestId()).last("FOR UPDATE"));
        if (previous.isEmpty()) return false;
        if (previous.size() != 1 || !Objects.equals(previous.get(0).getOperatorId(), operator)
                || !signature(req).equals(previous.get(0).getRequestHash())) {
            throw new ServiceException(409, "请求编号已用于其他操作");
        }
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public void advance(Long orderId, Long operator, DineOrderStateReqVO req) {
        StoreOrderDO order = lock(orderId);
        if (replayed(orderId, req.getRequestId(), req, operator)) return;
        if (!Objects.equals(order.getStateVersion(), req.getExpectedVersion())) conflict();
        if (req.getTargetState() == 30 || req.getTargetState() == 40) {
            throw new ServiceException(400, "请按商品明细操作制作与出品");
        }
        dine.advanceState(orderId, operator, req);
        audit(orderId, req.getRequestId(), req, operator);
    }

    @Transactional(rollbackFor = Exception.class)
    public void operate(Long orderId, Long operator, DineOrderItemOpReqVO req) {
        StoreOrderDO order = lock(orderId);
        operateLocked(order, operator, req);
    }

    @Transactional(rollbackFor = Exception.class)
    public void adjust(Long orderId, Long operator, co.yixiang.yshop.module.order.controller.app.production.ItemAdjustmentRequest req) {
        // 已成功的原请求先返回结果，不能因后续出品或结账导致重试再次执行。
        StoreOrderDO locator = requireOrder(orderId);
        tables.lockTableGroup(locator.getTableId());
        if (replayed(orderId, req.getRequestId(), req, operator)) return;
        StoreOrderDO order = lock(orderId);
        if (!Objects.equals(order.getTableId(), req.getExpectedTableId())
                || !Objects.equals(order.getStateVersion(), req.getExpectedVersion())) conflict();
        StoreOrderCartInfoDO item = items.selectById(req.getItemId());
        if (item == null || !orderId.equals(item.getOid()) || item.getNumber() <= 0) conflict();
        if (co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order)) {
            var batch = batches.list(orderId).stream().filter(b -> Objects.equals(b.getId(), item.getBatchId())).findFirst().orElseThrow();
            if (batch.getState() < 20 || batch.getState() >= 60) conflict();
        }
        operateLocked(order, operator, req);
    }

    private void operateLocked(StoreOrderDO order, Long operator, DineOrderItemOpReqVO req) {
        Long orderId = order.getId();
        if (replayed(orderId, req.getRequestId(), req, operator)) return;
        if ((!co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order) && order.getOrderState() < 20) || order.getOrderState() >= 60) conflict();
        if ("EXCHANGE".equalsIgnoreCase(req.getOp()) && (req.getNewProductId() == null
                || !Objects.equals(order.getShopId(), production.productShop(req.getNewProductId())))) {
            throw new ServiceException(400, "替换商品不存在或不属于本门店");
        }
        initialize(order);
        dine.operateItem(orderId, operator, req);
        if ("EXCHANGE".equalsIgnoreCase(req.getOp())) {
            StoreOrderCartInfoDO item = items.selectById(req.getItemId());
            DineProductionDO row = production.selectOne(DineProductionDO::getItemId, item.getId());
            reset(row, item); row.setServed(0); production.updateById(row);
            items.update(null, new LambdaUpdateWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getId, item.getId())
                    .set(StoreOrderCartInfoDO::getMakerId, null).set(StoreOrderCartInfoDO::getMadeTime, null)
                    .set(co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order), StoreOrderCartInfoDO::getServedTime, null));
        }
        audit(orderId, req.getRequestId(), req, operator);
        reconcile(orderId, operator);
    }

    @Transactional(rollbackFor = Exception.class)
    public void redeem(Long orderId, Long operator, DineDrinkBenefitRedeemReqVO req) {
        StoreOrderDO order = lock(orderId);
        if (replayed(orderId, req.getRequestId(), req, operator)) return;
        initialize(order);
        dine.redeemDrinkBenefit(orderId, operator, req);
        audit(orderId, req.getRequestId(), req, operator);
        reconcile(orderId, operator);
    }

    private void reconcile(Long orderId, Long operator) {
        StoreOrderDO order = orders.selectById(orderId);
        // 新增赠饮始终待制作，即便原单已经上桌；原始操作日志保留历史事实。
        Map<Long, DineProductionDO> known = rows(orderId);
        for (StoreOrderCartInfoDO item : items(orderId)) {
            if (!known.containsKey(item.getId())) insert(item, 0, 0);
        }
        if (co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order)) { batches.refresh(orderId, operator); dine.publishOrderSync(orderId); return; }
        boolean complete = allReady(order);
        if (!complete && order.getOrderState() >= 40 && order.getOrderState() < 60) {
            int changed = orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                    .eq(StoreOrderDO::getId, orderId).eq(StoreOrderDO::getStateVersion, order.getStateVersion())
                    .set(StoreOrderDO::getOrderState, 30).set(StoreOrderDO::getStateVersion, order.getStateVersion() + 1));
            if (changed != 1) conflict();
            tables.refresh(order.getTableId(), false);
        } else if (complete && order.getOrderState() == 30) {
            advanceExisting(order, operator, 40);
        }
        dine.publishOrderSync(orderId);
    }

    private StoreOrderDO requireOrder(Long id) {
        StoreOrderDO order = orders.selectById(id);
        var user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())) {
            throw new ServiceException(403, "仅员工可操作制作进度");
        }
        if (order == null || !Integer.valueOf(1).equals(order.getDineType()) || order.getTableId() == null) {
            throw new ServiceException(404, "堂食订单不存在");
        }
        Long shop = user.getShopId();
        if (shop != null && shop > 0 && !shop.equals(order.getShopId())) {
            throw new ServiceException(403, "不能操作其他门店的订单");
        }
        if (!permissions.hasAnyPermissions(user.getId(), "order:dine-order:query-all") && !Objects.equals(user.getId(), order.getServerId())) {
            throw new ServiceException(403, "只能操作本人订单");
        }
        return order;
    }

    private StoreOrderDO lock(Long id) {
        StoreOrderDO locator = requireOrder(id);
        tables.lockTableGroup(locator.getTableId());
        // 锁后重新读取，避免并发换桌或结账时沿用锁前快照。
        StoreOrderDO order = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, id).last("FOR UPDATE"));
        if (order == null || !Objects.equals(locator.getTableId(), order.getTableId())
                || !Objects.equals(locator.getShopId(), order.getShopId())) conflict();
        if (order.getOrderState() < 10 || order.getOrderState() >= 70 || Integer.valueOf(1).equals(order.getPaid())) conflict();
        if (co.yixiang.yshop.module.order.service.dineorder.DineSettlementGuard.locked(order)) conflict();
        return order;
    }

    private List<StoreOrderCartInfoDO> items(Long id) {
        return items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getOid, id)
                .gt(StoreOrderCartInfoDO::getNumber, 0).orderByAsc(StoreOrderCartInfoDO::getId));
    }

    private Map<Long, DineProductionDO> rows(Long id) {
        Map<Long, DineProductionDO> result = new HashMap<>();
        production.selectList(new LambdaQueryWrapper<DineProductionDO>().eq(DineProductionDO::getOrderId, id))
                .forEach(row -> result.put(row.getItemId(), row));
        return result;
    }

    private ProductionCounts counts(StoreOrderDO order, StoreOrderCartInfoDO item, DineProductionDO row) {
        if (row != null && Objects.equals(row.getProductId(), item.getProductId()) && Objects.equals(row.getSpec(), Objects.toString(item.getSpec(), ""))) {
            return ProductionCounts.of(item.getNumber(), row.getMaking(), row.getReady());
        }
        if (co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order)) return ProductionCounts.of(item.getNumber(), 0, 0);
        // 历史订单只推导展示，不补写虚构的制作记录和操作人。
        return ProductionCounts.of(item.getNumber(), order.getOrderState() == 30 ? item.getNumber() : 0,
                order.getOrderState() >= 40 ? item.getNumber() : 0);
    }

    private void initialize(StoreOrderDO order) {
        Map<Long, DineProductionDO> known = rows(order.getId());
        for (StoreOrderCartInfoDO item : items(order.getId())) {
            DineProductionDO row = known.get(item.getId());
            if (row == null) {
                ProductionCounts initial = counts(order, item, null);
                insert(item, initial.making(), initial.ready());
            } else if (!co.yixiang.yshop.module.order.service.dineorder.DineBatchService.enabled(order) && order.getOrderState() >= 40) {
                reset(row, item); row.setReady(item.getNumber()); production.updateById(row);
            } else if (!Objects.equals(row.getProductId(), item.getProductId()) || !Objects.equals(row.getSpec(), Objects.toString(item.getSpec(), ""))) {
                reset(row, item); production.updateById(row);
            }
        }
    }

    private void reset(DineProductionDO row, StoreOrderCartInfoDO item) {
        row.setProductId(item.getProductId()); row.setSpec(Objects.toString(item.getSpec(), "")); row.setMaking(0); row.setReady(0);
    }

    private void insert(StoreOrderCartInfoDO item, int making, int ready) {
        DineProductionDO row = new DineProductionDO();
        row.setOrderId(item.getOid()); row.setItemId(item.getId()); reset(row, item);
        // 尚未出品的新记录必然未上桌；历史已出品记录仍保留 NULL 待核对。
        if (ready == 0) row.setServed(0);
        row.setMaking(making); row.setReady(ready); production.insert(row);
    }

    private boolean allReady(StoreOrderDO order) {
        List<StoreOrderCartInfoDO> active = items(order.getId());
        Map<Long, DineProductionDO> known = rows(order.getId());
        return !active.isEmpty() && active.stream().allMatch(item -> counts(order, item, known.get(item.getId())).ready() == item.getNumber());
    }

    private void bump(StoreOrderDO order) {
        int changed = orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, order.getId())
                .eq(StoreOrderDO::getStateVersion, order.getStateVersion())
                .set(StoreOrderDO::getStateVersion, order.getStateVersion() + 1));
        if (changed != 1) conflict();
        order.setStateVersion(order.getStateVersion() + 1);
    }

    private void advanceExisting(StoreOrderDO order, Long operator, int target) {
        DineOrderStateReqVO req = new DineOrderStateReqVO();
        req.setTargetState(target); req.setExpectedVersion(order.getStateVersion()); req.setRequestId(UUID.randomUUID().toString());
        dine.advanceState(order.getId(), operator, req);
        order.setOrderState(target); order.setStateVersion(order.getStateVersion() + 1);
    }

    private String signature(Object req) {
        try { return DigestUtil.sha256Hex(json.writeValueAsString(req)); }
        catch (Exception e) { throw new IllegalStateException("制作请求序列化失败", e); }
    }

    private boolean replayed(Long id, String requestId, Object req, Long operator) {
        StoreOrderStatusDO log = logs.selectOne(new LambdaQueryWrapper<StoreOrderStatusDO>()
                .eq(StoreOrderStatusDO::getOid, id).eq(StoreOrderStatusDO::getChangeType, "PRODUCTION")
                .eq(StoreOrderStatusDO::getChangeMessage, requestId));
        if (log == null) return false;
        if (!Objects.equals(log.getOperatorId(), operator) || !signature(req).equals(log.getReason())) {
            throw new ServiceException(409, "请求编号已用于其他操作");
        }
        return true;
    }

    private void audit(Long id, String requestId, Object req, Long operator) {
        StoreOrderStatusDO log = new StoreOrderStatusDO();
        log.setOid(id); log.setOperatorId(operator); log.setChangeType("PRODUCTION");
        log.setChangeMessage(requestId); log.setReason(signature(req)); log.setChangeTime(LocalDateTime.now()); logs.insert(log);
        if (req instanceof ProductionRequest change) {
            StoreOrderStatusDO detail = new StoreOrderStatusDO();
            detail.setOid(id); detail.setOperatorId(operator); detail.setChangeType("PRODUCTION_" + change.getAction());
            detail.setChangeMessage("明细 #" + change.getItemId() + "，数量 " + change.getQuantity());
            detail.setChangeTime(LocalDateTime.now()); logs.insert(detail);
        }
    }

    private static void conflict() { throw new ServiceException(409, "订单状态已变化，请刷新后重试"); }
}
