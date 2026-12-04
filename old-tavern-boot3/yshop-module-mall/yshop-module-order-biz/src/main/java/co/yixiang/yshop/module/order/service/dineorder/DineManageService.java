package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.service.accounting.DineItemSnapshotService;

import cn.hutool.core.util.StrUtil;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.member.api.benefit.MemberPromotionGiftApi;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorderstatus.StoreOrderStatusMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.order.enums.ErrorCodeConstants.*;

@Service
public class DineManageService {
    @Resource private StoreOrderMapper orderMapper;
    @Resource private StoreOrderCartInfoMapper itemMapper;
    @Resource private StoreOrderStatusMapper logMapper;
    @Resource private DineOrderService dineOrderService;
    @Resource private MemberPromotionGiftApi memberPromotionGiftApi;
    @Resource private DineItemSnapshotService accounting;
    @Resource private co.yixiang.yshop.module.store.api.table.TableRuntimeApi tables;
    @Resource private DineBatchService batches;
    @Resource private co.yixiang.yshop.module.member.api.benefit.MemberDrinkBenefitApi memberDrinks;

    private LambdaQueryWrapper<StoreOrderDO> orders(DineManageQueryVO q) {
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        return new LambdaQueryWrapper<StoreOrderDO>().eq(StoreOrderDO::getDineType, 1)
                .eq(shopId != null && shopId > 0, StoreOrderDO::getShopId, shopId)
                .eq(q.getOid() != null, StoreOrderDO::getId, q.getOid())
                .like(StrUtil.isNotBlank(q.getOrderId()), StoreOrderDO::getOrderId, q.getOrderId())
                .and(q.getMemberId() != null, w -> w.eq(StoreOrderDO::getUid, q.getMemberId()).or().apply(
                        "dine_model=2 AND EXISTS (SELECT 1 FROM yshop_dine_order_batch b WHERE b.order_id=yshop_store_order.id AND b.member_id={0})", q.getMemberId()))
                .like(StrUtil.isNotBlank(q.getTableCode()), StoreOrderDO::getTableCode, q.getTableCode())
                .eq(q.getOrderState() != null, StoreOrderDO::getOrderState, q.getOrderState())
                .ge(q.getStartTime() != null, StoreOrderDO::getCreateTime, q.getStartTime())
                .le(q.getEndTime() != null, StoreOrderDO::getCreateTime, q.getEndTime());
    }

    public PageResult<StoreOrderDO> page(DineManageQueryVO q) {
        return orderMapper.selectPage(q, orders(q).orderByDesc(StoreOrderDO::getId));
    }

    public List<StoreOrderDO> export(DineManageQueryVO q) {
        return orderMapper.selectList(orders(q).orderByDesc(StoreOrderDO::getId));
    }

    /** 工作台只统计当天的堂食订单；营业额以已确认的线下收款为准。 */
    public DineDashboardRespVO dashboard() {
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        LocalDateTime start = LocalDateTime.now().with(LocalTime.MIN);
        List<StoreOrderDO> today = orderMapper.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getDineType, 1)
                .eq(shopId != null && shopId > 0, StoreOrderDO::getShopId, shopId)
                .ge(StoreOrderDO::getCreateTime, start));
        DineDashboardRespVO result = new DineDashboardRespVO();
        result.setOrderCount(today.size());
        List<StoreOrderDO> active = orderMapper.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getDineType, 1)
                .eq(shopId != null && shopId > 0, StoreOrderDO::getShopId, shopId)
                .between(StoreOrderDO::getOrderState, 10, 60));
        result.setActiveTableCount(active.stream()
                .map(StoreOrderDO::getTableId).filter(Objects::nonNull).distinct().count());
        result.setProducingCount(active.stream().filter(o -> Integer.valueOf(20).equals(o.getOrderState()) || Integer.valueOf(30).equals(o.getOrderState())).count());
        result.setWaitSettlementCount(active.stream().filter(o -> Integer.valueOf(60).equals(o.getOrderState())).count());
        result.setTurnover(today.stream().filter(o -> Integer.valueOf(1).equals(o.getPaid()))
                .map(o -> o.getPayableAmount() == null ? o.getPayPrice() : o.getPayableAmount())
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
        return result;
    }

    private StoreOrderDO order(Long id) {
        DineManageQueryVO q = new DineManageQueryVO();
        q.setOid(id);
        StoreOrderDO order = orderMapper.selectOne(orders(q));
        if (order == null) throw exception(STORE_ORDER_NOT_EXISTS);
        return order;
    }

    @Transactional(rollbackFor = Exception.class)
    public void advanceBatch(Long id, Long batchId, Long operator, co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO req) {
        if (!List.of(20, 50, -10).contains(req.getTargetState())) throw exception(PARAM_ERROR);
        batches.advance(order(id), batchId, req.getTargetState(), req.getExpectedVersion(), operator, req.getReason());
    }

    public Map<String, Object> detailV2(Long id) {
        var result = new LinkedHashMap<>(detail(id));
        result.put("batches", batches.list(id));
        return result;
    }

    public Map<String, Object> detail(Long id) {
        StoreOrderDO order = order(id);
        return Map.of("order", order, "items", items(id), "payable", payable(order));
    }

    private List<StoreOrderCartInfoDO> items(Long id) {
        return itemMapper.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                .eq(StoreOrderCartInfoDO::getOid, id).orderByAsc(StoreOrderCartInfoDO::getId));
    }

    public PageResult<StoreOrderStatusDO> logs(DineManageQueryVO q) {
        // 日志时间独立于下单时间；子查询限定堂食与当前门店，避免跨店读取。
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        String scope = "SELECT id FROM yshop_store_order WHERE dine_type = 1 AND deleted = 0";
        if (shopId != null && shopId > 0) scope += " AND shop_id = " + shopId;
        return logMapper.selectPage(q, new LambdaQueryWrapper<StoreOrderStatusDO>()
                .inSql(StoreOrderStatusDO::getOid, scope)
                .eq(q.getOid() != null, StoreOrderStatusDO::getOid, q.getOid())
                .eq(StrUtil.isNotBlank(q.getChangeType()), StoreOrderStatusDO::getChangeType, q.getChangeType())
                .eq(q.getOperatorId() != null, StoreOrderStatusDO::getOperatorId, q.getOperatorId())
                .ge(q.getStartTime() != null, StoreOrderStatusDO::getChangeTime, q.getStartTime())
                .le(q.getEndTime() != null, StoreOrderStatusDO::getChangeTime, q.getEndTime())
                .orderByDesc(StoreOrderStatusDO::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void operate(Long id, Long operator, DineManageOperationVO req) {
        StoreOrderDO order = order(id);
        tables.lockTables(List.of(order.getTableId()));
        order = order(id);
        String token = "requestId=" + req.getRequestId() + ";";
        if (logMapper.selectCount(new LambdaQueryWrapper<StoreOrderStatusDO>()
                .eq(StoreOrderStatusDO::getOid, id).likeRight(StoreOrderStatusDO::getChangeMessage, token)) > 0) return;
        if (!List.of(10, 20, 30, 40, 50, 60).contains(order.getOrderState()) || Integer.valueOf(1).equals(order.getPaid())
                || DineSettlementGuard.locked(order)) {
            throw exception(DINE_ORDER_STATE_INVALID);
        }
        if (StrUtil.isBlank(req.getReason())) throw exception(DINE_ORDER_REASON_REQUIRED);
        // 先取得订单版本写锁；结账和状态推进使用相同版本号，冲突时整笔事务回滚。
        int changed = orderMapper.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, id).eq(StoreOrderDO::getStateVersion, req.getExpectedVersion())
                .eq(StoreOrderDO::getOrderState, order.getOrderState())
                .set(StoreOrderDO::getStateVersion, req.getExpectedVersion() + 1));
        if (changed == 0) throw exception(DINE_ORDER_VERSION_CONFLICT);
        BigDecimal before = payable(order);
        String description;
        if ("ROUND".equals(req.getOp())) {
            BigDecimal deduction = before.subtract(before.setScale(0, RoundingMode.DOWN));
            if (deduction.signum() == 0) throw exception(DINE_ORDER_ROUNDING_NOT_NEEDED);
            order.setTotalPrice(order.getTotalPrice().subtract(deduction));
            description = "应收抹零至整元，减免=" + deduction;
        } else {
            StoreOrderCartInfoDO item = req.getItemId() == null ? null : itemMapper.selectById(req.getItemId());
            if (item == null || !id.equals(item.getOid()) || item.getNumber() <= 0) throw exception(DINE_ORDER_ITEM_NOT_EXISTS);
            description = "明细=" + item.getId() + "，商品=" + item.getTitle();
            BigDecimal lineAmount = item.getPrice().multiply(BigDecimal.valueOf(item.getNumber()));
            switch (req.getOp()) {
                case "REFUND" -> {
                    memberDrinks.returnForItem(id, item.getId());
                    if (DineBatchService.enabled(order)) batches.restoreStock(item);
                    order.setTotalPrice(order.getTotalPrice().subtract(lineAmount).max(BigDecimal.ZERO));
                    description += "，退回数量=" + item.getNumber() + "，金额=" + lineAmount;
                    itemMapper.updateById(StoreOrderCartInfoDO.builder().id(item.getId()).number(0).build());
                }
                case "GIFT" -> {
                    var gift=StoreOrderCartInfoDO.builder().oid(id).orderId(order.getOrderId())
                            .cartId(0L).productId(item.getProductId()).unique(UUID.randomUUID().toString())
                            .isAfterSales(0).title("赠饮-" + item.getTitle()).image(item.getImage()).number(1)
                            .spec(item.getSpec()).price(BigDecimal.ZERO).cartInfo("").batchId(item.getBatchId()).build();
                    itemMapper.insert(gift);
                    if (DineBatchService.enabled(order)) batches.initializeNewItem(gift);
                    accounting.capture(gift);
                    memberPromotionGiftApi.recordBenefitUsage(order.getUid(), id, operator, 2,
                            item.getTitle(), "后台人工赠饮：" + req.getReason().trim());
                    description += "，赠送同款一杯";
                }
                case "PRICE" -> {
                    if (req.getPrice() == null || req.getPrice().signum() < 0) throw exception(PARAM_ERROR);
                    order.setTotalPrice(order.getTotalPrice().add(req.getPrice().subtract(item.getPrice())
                            .multiply(BigDecimal.valueOf(item.getNumber()))).max(BigDecimal.ZERO));
                    description += "，单价=" + item.getPrice() + "→" + req.getPrice();
                    itemMapper.updateById(StoreOrderCartInfoDO.builder().id(item.getId()).price(req.getPrice()).build());
                }
                default -> throw exception(PARAM_ERROR);
            }
        }
        if (DineBatchService.enabled(order)) {
            if ("ROUND".equals(req.getOp())) batches.round(id, before.subtract(before.setScale(0, RoundingMode.DOWN)));
            batches.refresh(id, operator);
            order = orderMapper.selectById(id);
        }
        BigDecimal after = payable(order);
        orderMapper.updateById(StoreOrderDO.builder().id(id).totalPrice(order.getTotalPrice()).payPrice(after)
                .totalNum(items(id).stream().mapToInt(StoreOrderCartInfoDO::getNumber).sum()).build());
        logMapper.insert(StoreOrderStatusDO.builder().oid(id).operatorId(operator).changeTime(LocalDateTime.now())
                .changeType("ITEM_" + req.getOp()).reason(req.getReason().trim())
                .changeMessage(token + description + "；应收=" + before + "→" + after).build());
        dineOrderService.publishOrderSync(id);
    }

    public static BigDecimal payable(StoreOrderDO order) {
        return DinePayableAmount.of(order);
    }
}
