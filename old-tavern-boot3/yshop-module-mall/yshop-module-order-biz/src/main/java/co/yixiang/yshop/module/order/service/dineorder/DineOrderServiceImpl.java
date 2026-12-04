package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.service.accounting.DineItemSnapshotService;
import co.yixiang.yshop.module.order.service.accounting.DineProductionEventService;

import cn.hutool.core.util.StrUtil;
import co.yixiang.yshop.framework.common.enums.OrderInfoEnum;
import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderConfirmPaymentReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderItemOpReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineDrinkBenefitRedeemReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineTableSettlementReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO;
import co.yixiang.yshop.module.order.dal.mysql.production.DineProductionMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorderstatus.StoreOrderStatusMapper;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineOrderPageReqVO;
import co.yixiang.yshop.module.order.enums.DineOrderStateEnum;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.dataobject.storeproductattrvalue.StoreProductAttrValueDO;
import co.yixiang.yshop.module.product.service.storeproduct.AppStoreProductService;
import co.yixiang.yshop.module.product.service.storeproductattrvalue.StoreProductAttrValueService;
import co.yixiang.yshop.module.store.enums.TableStatusEnum;
import co.yixiang.yshop.module.store.service.table.TableService;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.member.api.benefit.MemberPromotionGiftApi;
import co.yixiang.yshop.module.member.api.benefit.MemberPromotionGiftReturnApi;
import co.yixiang.yshop.module.member.api.benefit.MemberDrinkBenefitApi;
import co.yixiang.yshop.module.store.api.tablet.TabletSyncApi;
import co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace;
import co.yixiang.yshop.module.store.api.setting.StoreOperationSettingApi;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.order.enums.ErrorCodeConstants.*;

/** 堂食新状态机的唯一写入口，避免旧商城状态字段被复用。 */
@Service
public class DineOrderServiceImpl implements DineOrderService {
    @Resource private StoreOrderMapper storeOrderMapper;
    @Resource private DineProductionMapper productionMapper;
    @Resource private StoreOrderCartInfoMapper cartInfoMapper;
    @Resource private StoreOrderStatusMapper orderStatusMapper;
    @Resource private StoreOrderStatusService orderStatusService;
    @Resource private TableService tableService;
    @Resource private TableRuntimeApi tableRuntimeApi;
    @Resource private WebSocketSenderApi webSocketSenderApi;
    @Resource private TabletSyncApi tabletSyncApi;
    @Resource private StoreOperationSettingApi operationSettings;
    @Resource private OperationReminderApi operationReminders;
    @Resource private MemberPromotionGiftApi memberPromotionGiftApi;
    @Resource private MemberPromotionGiftReturnApi promotionGiftReturnApi;
    @Resource private MemberDrinkBenefitApi memberDrinkBenefitApi;
    @Resource private co.yixiang.yshop.module.member.api.benefit.MemberServiceCardApi memberCards;
    @Resource private AppStoreProductService appStoreProductService;
    @Resource private StoreProductAttrValueService storeProductAttrValueService;
    @Resource private DineItemSnapshotService accounting;
    @Resource private KitchenPrintTaskService kitchenPrintTasks;
    @Resource private DineProductionEventService outputEvents;
    @Resource @org.springframework.context.annotation.Lazy private DineBatchService batchOrders;
    @Resource private ConsumptionLotteryReceiptService lotteryReceipts;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void advanceState(Long orderId, Long operatorId, DineOrderStateReqVO reqVO) {
        StoreOrderDO order = getDineOrder(orderId);
        lockTable(order);
        if (DineBatchService.enabled(order)) {
            if (reqVO.getTargetState() == 30 || reqVO.getTargetState() == 40) throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "请按商品明细操作制作与出品");
            batchOrders.advance(order, null, reqVO.getTargetState(), reqVO.getExpectedVersion(), operatorId, reqVO.getReason());
            return;
        }
        if (!isTransitionAllowed(order.getOrderState(), reqVO.getTargetState())) throw exception(DINE_ORDER_STATE_INVALID);
        DineSettlementGuard.requireSingle(order);
        if ((reqVO.getTargetState() == -10 || reqVO.getTargetState() == -20) && StrUtil.isBlank(reqVO.getReason())) {
            throw exception(DINE_ORDER_REASON_REQUIRED);
        }
        if (reqVO.getTargetState() == -10 && Integer.valueOf(1).equals(order.getPaid())) {
            throw exception(DINE_ORDER_STATE_INVALID);
        }
        updateState(order, reqVO.getExpectedVersion(), reqVO.getTargetState());
        if (reqVO.getTargetState() == -10) memberDrinkBenefitApi.returnForCancellation(orderId, null);
        if (reqVO.getTargetState() == -10 && order.getUid() != null && order.getUid() > 0
                && defaultAmount(order.getGiftAmount()).signum() > 0) {
            var returned = promotionGiftReturnApi.returnForCancellation(order.getUid(), orderId, order.getGiftAmount(), operatorId);
            if (returned.manualReview()) {
                operationReminders.createOrReopen(order.getShopId(), orderId, "MEMBER_GIFT_RETURN_REVIEW",
                        "取消订单促销权益待核对", "订单 #" + orderId + " 的促销抵扣 ¥" + order.getGiftAmount()
                                + " 无法按原来源自动返还，请核对权益流水；不得重复补发或转为余额。");
            }
        }
        if (DineOrderStateEnum.READY.getValue().equals(reqVO.getTargetState())) {
            outputEvents.recordBulkReady(order,operatorId,reqVO.getRequestId());
            cartInfoMapper.update(null, new LambdaUpdateWrapper<StoreOrderCartInfoDO>()
                    .eq(StoreOrderCartInfoDO::getOid, orderId)
                    .isNull(StoreOrderCartInfoDO::getMakerId)
                    .set(StoreOrderCartInfoDO::getMakerId, operatorId)
                    .set(StoreOrderCartInfoDO::getMadeTime, LocalDateTime.now()));
        }
        syncTableStatus(order, reqVO.getTargetState());
        orderStatusService.create(operatorId, orderId, "DINE_STATE", "状态推进至 " + reqVO.getTargetState(), reqVO.getReason());
        if (reqVO.getTargetState() != 20 && reqVO.getTargetState() != 30) operationReminders.closeByOrder(orderId, "PRODUCTION_TIMEOUT");
        publishOrderSync(orderId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void operateItem(Long orderId, Long operatorId, DineOrderItemOpReqVO reqVO) {
        StoreOrderDO order = getDineOrder(orderId);
        lockTable(order);
        if (DineSettlementGuard.locked(order)) {
            throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        }
        if (hasProcessedRequest(orderId, reqVO.getRequestId())) return;
        StoreOrderCartInfoDO item = cartInfoMapper.selectById(reqVO.getItemId());
        if (item == null || !orderId.equals(item.getOid())) throw exception(DINE_ORDER_ITEM_NOT_EXISTS);
        String op = reqVO.getOp().toUpperCase();
        BigDecimal exchangeDelta = null;
        if ("REFUND".equals(op)) {
            memberDrinkBenefitApi.returnForItem(orderId, item.getId());
            if (DineBatchService.enabled(order) && item.getNumber() > 0) {
                batchOrders.restoreStock(item);
            }
            BigDecimal deduction = item.getPrice().multiply(BigDecimal.valueOf(item.getNumber()));
            cartInfoMapper.updateById(StoreOrderCartInfoDO.builder().id(item.getId()).number(0).build());
            storeOrderMapper.updateById(StoreOrderDO.builder().id(orderId)
                    .totalPrice(order.getTotalPrice().subtract(deduction)).payPrice(order.getPayPrice().subtract(deduction)).build());
        } else if ("GIFT".equals(op)) {
            StoreOrderCartInfoDO gift = StoreOrderCartInfoDO.builder().oid(orderId).orderId(order.getOrderId())
                    .cartId(0L).productId(item.getProductId()).unique(cn.hutool.core.util.IdUtil.simpleUUID())
                    .isAfterSales(0).title("赠饮-" + item.getTitle()).image(item.getImage()).number(1)
                    .spec(item.getSpec()).price(BigDecimal.ZERO).cartInfo("").batchId(item.getBatchId()).build();
            cartInfoMapper.insert(gift);
            if (DineBatchService.enabled(order)) batchOrders.initializeNewItem(gift);
            accounting.capture(gift);
            memberPromotionGiftApi.recordBenefitUsage(order.getUid(), orderId, operatorId, 2,
                    item.getTitle(), StrUtil.isBlank(reqVO.getReason()) ? "赠饮" : "赠饮：" + reqVO.getReason());
        } else if ("EXCHANGE".equals(op) && reqVO.getNewProductId() != null && StrUtil.isNotBlank(reqVO.getNewSpec())) {
            memberDrinkBenefitApi.returnForItem(orderId, item.getId());
            String sku = StrUtil.replace(reqVO.getNewSpec(), "|", ",");
            StoreProductDO product = appStoreProductService.getById(reqVO.getNewProductId());
            StoreProductAttrValueDO attrValue = storeProductAttrValueService.getOne(new LambdaQueryWrapper<StoreProductAttrValueDO>()
                    .eq(StoreProductAttrValueDO::getProductId, reqVO.getNewProductId())
                    .eq(StoreProductAttrValueDO::getSku, sku));
            if (product == null || attrValue == null) throw exception(PARAM_ERROR);
            appStoreProductService.checkProductStock(order.getUid(), reqVO.getNewProductId(), item.getNumber(), sku);
            appStoreProductService.decProductStock(item.getNumber(), reqVO.getNewProductId(), sku, 0L, "");
            if (DineBatchService.enabled(order)) batchOrders.restoreStock(item);
            else appStoreProductService.incProductStock(item.getNumber(), item.getProductId(), item.getSpec(), 0L, "");
            exchangeDelta = attrValue.getPrice().subtract(item.getPrice()).multiply(BigDecimal.valueOf(item.getNumber()));
            cartInfoMapper.updateById(StoreOrderCartInfoDO.builder().id(item.getId()).productId(reqVO.getNewProductId())
                    .title(product.getStoreName()).image(product.getImage()).spec(reqVO.getNewSpec()).price(attrValue.getPrice()).build());
            if (DineBatchService.enabled(order)) {
                cartInfoMapper.update(null, new LambdaUpdateWrapper<StoreOrderCartInfoDO>()
                        .eq(StoreOrderCartInfoDO::getId, item.getId()).set(StoreOrderCartInfoDO::getServedTime, null)
                        .set(StoreOrderCartInfoDO::getMakerId, null).set(StoreOrderCartInfoDO::getMadeTime, null));
                var progress = productionMapper.selectOne(DineProductionDO::getItemId, item.getId());
                if (progress == null) {
                    progress = new DineProductionDO(); progress.setOrderId(orderId); progress.setItemId(item.getId());
                    progress.setProductId(reqVO.getNewProductId()); progress.setSpec(reqVO.getNewSpec());
                    progress.setMaking(0); progress.setReady(0); progress.setServed(0); productionMapper.insert(progress);
                } else {
                    productionMapper.update(null, new LambdaUpdateWrapper<DineProductionDO>().eq(DineProductionDO::getId, progress.getId())
                            .set(DineProductionDO::getProductId, reqVO.getNewProductId()).set(DineProductionDO::getSpec, reqVO.getNewSpec())
                            .set(DineProductionDO::getMaking, 0).set(DineProductionDO::getReady, 0).set(DineProductionDO::getServed, 0));
                }
            }
            accounting.exchange(cartInfoMapper.selectById(item.getId()));
        } else if ("REMARK".equals(op) && StrUtil.isNotBlank(reqVO.getRemark())) {
            cartInfoMapper.updateById(StoreOrderCartInfoDO.builder().id(item.getId()).cartInfo(reqVO.getRemark()).build());
        } else {
            throw exception(PARAM_ERROR);
        }
        LambdaUpdateWrapper<StoreOrderDO> update = new LambdaUpdateWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, orderId)
                .eq(StoreOrderDO::getStateVersion, order.getStateVersion())
                .set(StoreOrderDO::getStateVersion, order.getStateVersion() + 1);
        if (exchangeDelta != null) {
            update.set(StoreOrderDO::getTotalPrice, order.getTotalPrice().add(exchangeDelta))
                    .set(StoreOrderDO::getPayPrice, order.getPayPrice().add(exchangeDelta));
        }
        int changed = storeOrderMapper.update(null, update);
        if (changed == 0) throw exception(DINE_ORDER_VERSION_CONFLICT);
        if (DineBatchService.enabled(order)) batchOrders.refresh(orderId, operatorId);
        orderStatusService.create(operatorId, orderId, "ITEM_" + op, "requestId=" + reqVO.getRequestId(), reqVO.getReason());
        publishOrderSync(orderId);
    }

    @Override
    public List<MemberDrinkBenefitApi.DrinkBenefit> availableDrinkBenefits(Long orderId, Long itemId) {
        StoreOrderDO order = getDineOrder(orderId);
        if (order.getOrderState() == null || order.getOrderState() < 20 || order.getOrderState() >= 60) return List.of();
        StoreOrderCartInfoDO item = cartInfoMapper.selectById(itemId);
        if (item == null || !orderId.equals(item.getOid()) || item.getNumber() == null || item.getNumber() <= 0) {
            throw exception(DINE_ORDER_ITEM_NOT_EXISTS);
        }
        return memberDrinkBenefitApi.available(batchOrders.memberOf(item, order), orderId, item.getProductId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void redeemDrinkBenefit(Long orderId, Long operatorId, DineDrinkBenefitRedeemReqVO reqVO) {
        StoreOrderDO order = getDineOrder(orderId);
        lockTable(order);
        if (order.getOrderState() == null || order.getOrderState() < 20 || order.getOrderState() >= 60
                || (order.getPayType() != null && order.getPayType().startsWith("online_pending_"))) {
            throw exception(DINE_ORDER_STATE_INVALID);
        }
        if (hasProcessedRequest(orderId, reqVO.getRequestId())) return;
        StoreOrderCartInfoDO item = cartInfoMapper.selectById(reqVO.getItemId());
        if (item == null || !orderId.equals(item.getOid()) || item.getNumber() == null || item.getNumber() <= 0) {
            throw exception(DINE_ORDER_ITEM_NOT_EXISTS);
        }
        appStoreProductService.checkProductStock(order.getUid(), item.getProductId(), 1, item.getSpec());
        appStoreProductService.decProductStock(1, item.getProductId(), item.getSpec(), 0L, "");
        memberDrinkBenefitApi.redeem(batchOrders.memberOf(item, order), orderId, item.getProductId(), reqVO.getConfigId(), operatorId, item.getTitle(), reqVO.getRequestId(), item.getBatchId());
        StoreOrderCartInfoDO gift = StoreOrderCartInfoDO.builder().oid(orderId).orderId(order.getOrderId())
                .cartId(0L).productId(item.getProductId()).unique(cn.hutool.core.util.IdUtil.simpleUUID())
                .isAfterSales(0).title("会员赠饮-" + item.getTitle()).image(item.getImage()).number(1)
                .spec(item.getSpec()).price(BigDecimal.ZERO).cartInfo("").batchId(item.getBatchId()).build();
        cartInfoMapper.insert(gift);
        if (DineBatchService.enabled(order)) batchOrders.initializeNewItem(gift);
        if (kitchenPrintTasks != null) kitchenPrintTasks.invalidateBatch(item.getBatchId());
        memberDrinkBenefitApi.attachItem(reqVO.getRequestId(), gift.getId());
        accounting.capture(gift);
        int changed = storeOrderMapper.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, orderId).eq(StoreOrderDO::getStateVersion, order.getStateVersion())
                .set(StoreOrderDO::getStateVersion, order.getStateVersion() + 1));
        if (changed == 0) throw exception(DINE_ORDER_VERSION_CONFLICT);
        orderStatusService.create(operatorId, orderId, "ITEM_MEMBER_GIFT", "requestId=" + reqVO.getRequestId(), "会员赠饮权益核销");
        publishOrderSync(orderId);
    }

    @Override
    public Map<String, Object> settlementPreview(Long orderId) {
        StoreOrderDO order = getDineOrder(orderId);
        BigDecimal voucher = defaultAmount(order.getVoucherAmount());
        BigDecimal gift = defaultAmount(order.getGiftAmount());
        BigDecimal payable = DinePayableAmount.of(order);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId); result.put("totalAmount", order.getTotalPrice());
        result.put("voucherAmount", voucher); result.put("giftAmount", gift); result.put("payableAmount", payable);
        result.put("paymentCode", ""); // 收款码由门店配置接入，空串明确表示未配置
        return result;
    }

    @Override
    public Map<String, Object> tableSettlementPreview(Long tableId) {
        List<StoreOrderDO> orders = getActiveTableOrders(tableId);
        if (orders.isEmpty()) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        BigDecimal payable = BigDecimal.ZERO;
        List<Map<String, Object>> orderPreviews = new java.util.ArrayList<>();
        boolean settleable = true;
        for (StoreOrderDO order : orders) {
            BigDecimal amount = calculatePayable(order);
            payable = payable.add(amount);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", order.getId());
            item.put("orderId", order.getOrderId());
            item.put("orderState", order.getOrderState());
            item.put("expectedVersion", order.getStateVersion());
            item.put("payableAmount", amount);
            orderPreviews.add(item);
            settleable &= DineOrderStateEnum.WAIT_SETTLEMENT.getValue().equals(order.getOrderState())
                    && (order.getPayType() == null || !order.getPayType().startsWith("online_pending_"));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tableId", tableId);
        result.put("settleable", settleable);
        result.put("payableAmount", payable);
        result.put("orders", orderPreviews);
        return result;
    }

    @Override
    public Map<String, Object> getStaffSnapshot(Long orderId) {
        StoreOrderDO order = getDineOrder(orderId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", order.getId());
        result.put("orderNo", order.getOrderId());
        result.put("memberBound", DineBatchService.enabled(order) || order.getUid() != null && order.getUid() > 0);
        result.put("dineModel", order.getDineModel());
        if (DineBatchService.enabled(order)) {
            var batches = batchOrders.list(orderId);
            var cards = memberCards.cards(batches.stream().map(b -> b.getMemberId()).toList());
            result.put("batches", batches.stream().map(b -> {
                Map<String, Object> row = new LinkedHashMap<>(); row.put("batchId", b.getId()); row.put("batchNo", b.getBatchNo()); row.put("state", b.getState());
                row.put("memberBound", b.getMemberId() != null && b.getMemberId() > 0); row.put("remark", b.getRemark() == null ? "" : b.getRemark()); row.put("serviceCard", cards.get(b.getMemberId())); return row;
            }).toList());
        }
        result.put("tableCode", order.getTableCode());
        result.put("orderState", order.getOrderState());
        result.put("stateVersion", order.getStateVersion());
        result.put("onlinePaymentPending", order.getPayType() != null && order.getPayType().startsWith("online_pending_"));
        result.put("tableSettlementPending", DineSettlementGuard.grouped(order));
        // 明细供服务员端订单调整（退菜/赠饮/备注）选用；number=0 表示已退
        List<Map<String, Object>> items = new java.util.ArrayList<>();
        for (StoreOrderCartInfoDO info : cartInfoMapper.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                .eq(StoreOrderCartInfoDO::getOid, orderId).orderByAsc(StoreOrderCartInfoDO::getId))) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("itemId", info.getId());
            item.put("batchId", info.getBatchId());
            item.put("title", info.getTitle());
            item.put("spec", info.getSpec());
            item.put("number", info.getNumber());
            item.put("price", info.getPrice());
            items.add(item);
        }
        result.put("items", items);
        return result;
    }

    @Override
    public Map<String, Object> getStaffTableSnapshot(Long tableId) {
        List<Map<String, Object>> orders = getActiveTableOrders(tableId).stream()
                .map(order -> getStaffSnapshot(order.getId())).toList();
        return Map.of("tableId", tableId, "orders", orders);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmOfflinePayment(Long orderId, Long operatorId, DineOrderConfirmPaymentReqVO reqVO) {
        StoreOrderDO order = getDineOrder(orderId);
        lockTable(order);
        // 等待同桌事务后使用当前读，避免并发重试仍读取结账前的快照。
        order = storeOrderMapper.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, orderId).last("FOR UPDATE"));
        if (order == null) throw exception(STORE_ORDER_NOT_EXISTS);
        DineSettlementGuard.requireSingle(order);
        if (isOfflinePaymentReplay(order, operatorId, reqVO)) return;
        if (!DineOrderStateEnum.WAIT_SETTLEMENT.getValue().equals(order.getOrderState())
                || (order.getPayType() != null && order.getPayType().startsWith("online_pending_"))) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        BigDecimal payable = calculatePayable(order);
        LocalDateTime confirmedAt = LocalDateTime.now().withNano(0);
        int changed = storeOrderMapper.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, orderId).eq(StoreOrderDO::getStateVersion, reqVO.getExpectedVersion())
                .set(StoreOrderDO::getOrderState, DineOrderStateEnum.SETTLED.getValue())
                .set(StoreOrderDO::getStateVersion, reqVO.getExpectedVersion() + 1)
                .set(StoreOrderDO::getPayableAmount, payable).set(StoreOrderDO::getPayOfflineTime, confirmedAt)
                .set(StoreOrderDO::getPayOfflineOperatorId, operatorId).set(StoreOrderDO::getPaid, OrderInfoEnum.PAY_STATUS_1.getValue())
                .set(StoreOrderDO::getPayType, "offline"));
        if (changed == 0) throw exception(DINE_ORDER_VERSION_CONFLICT);
        if (DineBatchService.enabled(order)) lotteryReceipts.capture(order, payable, confirmedAt);
        if (order.getTableId() != null) {
            tableRuntimeApi.markSettled(order.getTableId());
        }
        orderStatusService.create(operatorId, orderId, "OFFLINE_PAYMENT", "确认线下到账，应收=" + payable + ";requestId=" + reqVO.getRequestId(), null);
        operationReminders.closeByOrder(orderId, "WAIT_SETTLEMENT");
        operationReminders.closeByOrder(orderId, "PAYMENT_ASSISTANCE");
        publishOrderSync(orderId);
    }

    private boolean isOfflinePaymentReplay(StoreOrderDO order, Long operatorId, DineOrderConfirmPaymentReqVO reqVO) {
        if (!DineOrderStateEnum.SETTLED.getValue().equals(order.getOrderState()) || !Integer.valueOf(1).equals(order.getPaid())
                || !"offline".equals(order.getPayType()) || !Objects.equals(operatorId, order.getPayOfflineOperatorId())
                || reqVO.getExpectedVersion() == null || !Objects.equals(order.getStateVersion(), reqVO.getExpectedVersion() + 1)
                || StrUtil.isBlank(reqVO.getRequestId())) return false;
        // 日志也使用当前读；比较完整请求 ID，避免前缀、通配符和分隔符造成误匹配。
        return orderStatusMapper.selectList(new LambdaQueryWrapper<StoreOrderStatusDO>()
                .eq(StoreOrderStatusDO::getOid, order.getId()).eq(StoreOrderStatusDO::getOperatorId, operatorId)
                .eq(StoreOrderStatusDO::getChangeType, "OFFLINE_PAYMENT").last("FOR UPDATE"))
                .stream().map(StoreOrderStatusDO::getChangeMessage).filter(Objects::nonNull)
                .anyMatch(message -> {
                    int requestStart = message.indexOf(";requestId=");
                    return message.startsWith("确认线下到账，应收=") && requestStart >= 0
                            && message.substring(requestStart + ";requestId=".length()).equals(reqVO.getRequestId());
                });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmTableOfflinePayment(Long tableId, Long operatorId, DineTableSettlementReqVO reqVO) {
        tableRuntimeApi.lockTableGroup(tableId);
        List<StoreOrderDO> orders = getActiveTableOrders(tableId);
        if (orders.isEmpty() || orders.stream().anyMatch(order ->
                !DineOrderStateEnum.WAIT_SETTLEMENT.getValue().equals(order.getOrderState())
                        || DineSettlementGuard.grouped(order)
                        || (order.getPayType() != null && order.getPayType().startsWith("online_pending_"))
                        || !Objects.equals(reqVO.getExpectedVersions().get(order.getId()), order.getStateVersion()))
                || orders.size() != reqVO.getExpectedVersions().size()) {
            throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        }
        LocalDateTime confirmedAt = LocalDateTime.now().withNano(0);
        for (StoreOrderDO order : orders) {
            BigDecimal payable = calculatePayable(order);
            int changed = storeOrderMapper.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                    .eq(StoreOrderDO::getId, order.getId()).eq(StoreOrderDO::getStateVersion, order.getStateVersion())
                    .set(StoreOrderDO::getOrderState, DineOrderStateEnum.SETTLED.getValue())
                    .set(StoreOrderDO::getStateVersion, order.getStateVersion() + 1)
                    .set(StoreOrderDO::getPayableAmount, payable).set(StoreOrderDO::getPayOfflineTime, confirmedAt)
                    .set(StoreOrderDO::getPayOfflineOperatorId, operatorId).set(StoreOrderDO::getPaid, OrderInfoEnum.PAY_STATUS_1.getValue())
                    .set(StoreOrderDO::getPayType, "offline"));
            if (changed == 0) throw exception(DINE_ORDER_VERSION_CONFLICT);
            if (DineBatchService.enabled(order)) lotteryReceipts.capture(order, payable, confirmedAt);
            orderStatusService.create(operatorId, order.getId(), "OFFLINE_PAYMENT",
                    "整桌确认线下到账，应收=" + payable + ";requestId=" + reqVO.getRequestId(), null);
            operationReminders.closeByOrder(order.getId(), "WAIT_SETTLEMENT");
            operationReminders.closeByOrder(order.getId(), "PAYMENT_ASSISTANCE");
        }
        tableRuntimeApi.markSettled(tableId);
        orders.forEach(order -> publishOrderSync(order.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmOnlinePayment(String orderNo, String payType, BigDecimal paidAmount) {
        StoreOrderDO order = storeOrderMapper.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getOrderId, orderNo).eq(StoreOrderDO::getDineType, 1));
        if (order == null) throw exception(STORE_ORDER_NOT_EXISTS);
        if (paidAmount == null || order.getPayableAmount() == null
                || paidAmount.compareTo(order.getPayableAmount()) != 0) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        lockTable(order);
        if (DineOrderStateEnum.SETTLED.getValue().equals(order.getOrderState())
                && Integer.valueOf(1).equals(order.getPaid()) && payType.equals(order.getPayType())) return;
        if (!DineOrderStateEnum.WAIT_SETTLEMENT.getValue().equals(order.getOrderState())
                || !Integer.valueOf(0).equals(order.getPaid())
                || !Objects.equals("online_pending_" + payType, order.getPayType())) {
            throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        }
        LocalDateTime confirmedAt = LocalDateTime.now().withNano(0);
        int changed = storeOrderMapper.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, order.getId()).eq(StoreOrderDO::getStateVersion, order.getStateVersion())
                .eq(StoreOrderDO::getPaid, 0).eq(StoreOrderDO::getPayType, "online_pending_" + payType)
                .set(StoreOrderDO::getOrderState, DineOrderStateEnum.SETTLED.getValue())
                .set(StoreOrderDO::getStateVersion, order.getStateVersion() + 1)
                .set(StoreOrderDO::getPaid, 1).set(StoreOrderDO::getPayType, payType)
                .set(StoreOrderDO::getPayTime, confirmedAt));
        if (changed == 0) throw exception(DINE_ORDER_VERSION_CONFLICT);
        if (DineBatchService.enabled(order)) lotteryReceipts.capture(order, paidAmount, confirmedAt);
        if (order.getTableId() != null) tableRuntimeApi.markSettled(order.getTableId());
        orderStatusService.create(0L, order.getId(), "ONLINE_PAYMENT", "线上支付到账，渠道=" + payType
                + "，应收=" + order.getPayableAmount(), null);
        operationReminders.closeByOrder(order.getId(), "WAIT_SETTLEMENT");
        operationReminders.closeByOrder(order.getId(), "PAYMENT_ASSISTANCE");
        publishOrderSync(order.getId());
    }

    @Override
    public void publishOrderSync(Long orderId) {
        var attributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        OrderTimingTrace timing = attributes instanceof org.springframework.web.context.request.ServletRequestAttributes servlet
                && servlet.getRequest().getAttribute(OrderTimingTrace.ATTRIBUTE) instanceof OrderTimingTrace trace
                && orderId.equals(trace.orderId()) ? trace : null;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { doPublishOrderSync(orderId, timing); }
            });
            return;
        }
        doPublishOrderSync(orderId, timing);
    }

    /** 只在事务提交后读取并广播，避免客户端收到最终回滚的状态。 */
    private void doPublishOrderSync(Long orderId, OrderTimingTrace pendingTiming) {
        OrderTimingTrace timing = pendingTiming == null ? null : pendingTiming.committed();
        var attributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (timing != null && attributes instanceof org.springframework.web.context.request.ServletRequestAttributes servlet)
            servlet.getRequest().setAttribute(OrderTimingTrace.ATTRIBUTE, timing);
        if (timing != null) org.slf4j.LoggerFactory.getLogger(getClass()).info("ORDER_TIMING {}",
                co.yixiang.yshop.framework.common.util.json.JsonUtils.toJsonString(Map.of(
                        "stage", "committed", "traceId", timing.traceId(), "at", timing.committedAt(),
                        "orderId", timing.orderId(), "tableId", timing.tableId(), "batchId", timing.batchId())));
        StoreOrderDO order = storeOrderMapper.selectById(orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getDineType())) return;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("eventId", UUID.randomUUID().toString());
        data.put("sync", "delta");
        data.put("version", order.getStateVersion()); data.put("orderId", order.getId()); data.put("tableId", order.getTableId()); data.put("tableCode", order.getTableCode());
        data.put("orderState", order.getOrderState()); data.put("isTimeout", order.getIsTimeout());
        data.put("items", cartInfoMapper.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getOid, orderId)));
        if (timing != null) {
            timing = timing.sending();
            data.put("timing", timing);
            org.slf4j.LoggerFactory.getLogger(getClass()).info("ORDER_TIMING {}",
                    co.yixiang.yshop.framework.common.util.json.JsonUtils.toJsonString(Map.of(
                            "stage", "notify_send", "client", "staff", "traceId", timing.traceId(), "at", timing.sentAt())));
        }
        webSocketSenderApi.sendObject(UserTypeEnum.ADMIN.getValue(), "order-sync", data);
        tabletSyncApi.syncOrder(order.getShopId(), data, timing);
        if (DineBatchService.enabled(order)) {
            batchOrders.list(orderId).stream().map(co.yixiang.yshop.module.order.dal.dataobject.storeorder.DineOrderBatchDO::getMemberId)
                    .filter(id -> id != null && id > 0).distinct()
                    .forEach(id -> webSocketSenderApi.sendObject(UserTypeEnum.MEMBER.getValue(), id, "order-sync", data));
        } else if (order.getUid() != null && order.getUid() > 0) {
            webSocketSenderApi.sendObject(UserTypeEnum.MEMBER.getValue(), order.getUid(), "order-sync", data);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int markTimeoutOrders(int timeoutMinutes) {
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(timeoutMinutes);
        List<StoreOrderDO> orders = storeOrderMapper.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getDineType, 1).in(StoreOrderDO::getOrderState, 20, 30).eq(StoreOrderDO::getIsTimeout, false)
                .lt(StoreOrderDO::getCreateTime, deadline));
        orders.removeIf(order -> DineBatchService.enabled(order) && batchOrders.list(order.getId()).stream()
                .noneMatch(batch -> List.of(20, 30).contains(batch.getState()) && batch.getCreateTime().isBefore(deadline)));
        orders.forEach(order -> {
            storeOrderMapper.updateById(StoreOrderDO.builder().id(order.getId()).isTimeout(true).build());
            publishOrderSync(order.getId());
            if (operationSettings.isOrderReminderEnabled(order.getShopId()) && operationReminders.createOrReopen(order.getShopId(), order.getId(),
                    "PRODUCTION_TIMEOUT", "制作超时", "桌台 " + order.getTableCode() + " 的订单已超过制作时限")) {
                sendAlert(order, "制作超时", "桌台 " + order.getTableCode() + " 的订单已超过制作时限");
            }
        });
        return orders.size();
    }

    @Override
    public int remindWaitSettlementOrders(int timeoutMinutes) {
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(timeoutMinutes);
        List<StoreOrderDO> orders = storeOrderMapper.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getDineType, 1).eq(StoreOrderDO::getOrderState, DineOrderStateEnum.WAIT_SETTLEMENT.getValue()));
        int count = 0;
        for (StoreOrderDO order : orders) {
            StoreOrderStatusDO stateLog = orderStatusMapper.selectList(new LambdaQueryWrapper<StoreOrderStatusDO>()
                    .eq(StoreOrderStatusDO::getOid, order.getId()).eq(StoreOrderStatusDO::getChangeType, "DINE_STATE")
                    .likeRight(StoreOrderStatusDO::getChangeMessage, "状态推进至 60").orderByDesc(StoreOrderStatusDO::getId).last("LIMIT 1"))
                    .stream().findFirst().orElse(null);
            if (stateLog == null || stateLog.getChangeTime() == null || stateLog.getChangeTime().isAfter(deadline)) continue;
            if (operationSettings.isOrderReminderEnabled(order.getShopId()) && operationReminders.createOrReopen(order.getShopId(), order.getId(),
                    "WAIT_SETTLEMENT", "待结账提醒", "桌台 " + order.getTableCode() + " 已待结账超过 " + timeoutMinutes + " 分钟")) {
                sendAlert(order, "待结账提醒", "桌台 " + order.getTableCode() + " 已待结账超过 " + timeoutMinutes + " 分钟");
                count++;
            }
        }
        return count;
    }

    private void sendAlert(StoreOrderDO order, String title, String message) {
        webSocketSenderApi.sendObject(UserTypeEnum.ADMIN.getValue(), "operation-alert", Map.of(
                "shopId", order.getShopId(), "orderId", order.getId(), "title", title, "message", message));
    }

    @Override
    public PageResult<StoreOrderDO> getPage(DineOrderPageReqVO reqVO) {
        return storeOrderMapper.selectPage(reqVO, new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getDineType, 1).eq(reqVO.getOrderState() != null, StoreOrderDO::getOrderState, reqVO.getOrderState())
                .eq(reqVO.getTableId() != null, StoreOrderDO::getTableId, reqVO.getTableId())
                .like(StrUtil.isNotBlank(reqVO.getTableCode()), StoreOrderDO::getTableCode, reqVO.getTableCode())
                .orderByDesc(StoreOrderDO::getId));
    }

    @Override
    public List<StoreOrderStatusDO> getOperationLogs(Long orderId) {
        return orderStatusMapper.selectList(new LambdaQueryWrapper<StoreOrderStatusDO>()
                .eq(StoreOrderStatusDO::getOid, orderId).orderByDesc(StoreOrderStatusDO::getChangeTime));
    }

    private StoreOrderDO getDineOrder(Long id) {
        StoreOrderDO order = storeOrderMapper.selectById(id);
        if (order == null) throw exception(STORE_ORDER_NOT_EXISTS);
        if (!Integer.valueOf(1).equals(order.getDineType())) throw exception(DINE_ORDER_STATE_INVALID);
        return order;
    }
    private void lockTable(StoreOrderDO order) {
        if (order.getTableId() != null) tableRuntimeApi.lockTableGroup(order.getTableId());
    }
    private void updateState(StoreOrderDO order, Integer version, Integer target) {
        int changed = storeOrderMapper.update(null, new LambdaUpdateWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, order.getId())
                .eq(StoreOrderDO::getStateVersion, version).set(StoreOrderDO::getOrderState, target).set(StoreOrderDO::getStateVersion, version + 1));
        if (changed == 0) throw exception(DINE_ORDER_VERSION_CONFLICT);
    }
    private void syncTableStatus(StoreOrderDO order, Integer state) {
        if (order.getTableId() != null) {
            tableRuntimeApi.refresh(order.getTableId(), state == -10 || state == -20);
        }
    }
    private boolean isTransitionAllowed(Integer current, Integer target) {
        return (current == 10 && (target == 20 || target == -10)) || (current == 20 && (target == 30 || target == -10))
                || (current == 30 && target == 40) || (current == 40 && target == 50) || (current == 50 && target == 60);
    }
    private BigDecimal defaultAmount(BigDecimal amount) { return amount == null ? BigDecimal.ZERO : amount; }
    private BigDecimal calculatePayable(StoreOrderDO order) {
        return DinePayableAmount.of(order);
    }
    private List<StoreOrderDO> getActiveTableOrders(Long tableId) {
        return storeOrderMapper.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getTableId, tableId).eq(StoreOrderDO::getDineType, 1)
                .between(StoreOrderDO::getOrderState, DineOrderStateEnum.PENDING_CONFIRM.getValue(),
                        DineOrderStateEnum.WAIT_SETTLEMENT.getValue()).orderByAsc(StoreOrderDO::getId));
    }
    private boolean hasProcessedRequest(Long orderId, String requestId) {
        return orderStatusMapper.selectCount(new LambdaQueryWrapper<StoreOrderStatusDO>().eq(StoreOrderStatusDO::getOid, orderId)
                .like(StoreOrderStatusDO::getChangeMessage, "requestId=" + requestId)) > 0;
    }
}
