package co.yixiang.yshop.module.order.service.dineorder;

import cn.hutool.core.util.IdUtil;
import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.*;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.production.DineProductionMapper;
import co.yixiang.yshop.module.order.service.accounting.DineItemSnapshotService;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.member.api.benefit.*;
import co.yixiang.yshop.module.member.api.user.MemberUserApi;
import co.yixiang.yshop.module.product.api.stock.OfflineOrderStockApi;
import co.yixiang.yshop.module.product.service.storeproduct.AppStoreProductService;
import co.yixiang.yshop.module.product.service.storeproductattrvalue.StoreProductAttrValueService;
import co.yixiang.yshop.module.product.dal.dataobject.storeproductattrvalue.StoreProductAttrValueDO;
import co.yixiang.yshop.module.store.api.table.*;
import co.yixiang.yshop.module.store.service.table.TableService;
import co.yixiang.yshop.module.coupon.service.couponuser.AppCouponUserService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** 主订单只记汇总；每个提交请求对应独立、可追溯的点单批次。 */
@Service
@Transactional(rollbackFor = Exception.class)
public class DineBatchService {
    @jakarta.annotation.Resource private co.yixiang.yshop.module.member.api.benefit.MemberDrinkBenefitApi memberDrinks;
    @Resource private StoreOrderMapper orders;
    @Resource private StoreOrderCartInfoMapper items;
    @Resource private DineOrderBatchMapper batches;
    @Resource private DineProductionMapper production;
    @Resource private TableRuntimeApi tables;
    @Resource private co.yixiang.yshop.module.store.service.table.AppTableService sessions;
    @Resource private TableService tableService;
    @Resource private co.yixiang.yshop.module.store.service.storeshop.AppStoreShopService shops;
    @Resource private AppStoreProductService products;
    @Resource private StoreProductAttrValueService prices;
    @Resource private OfflineOrderStockApi stock;
    @Resource private MemberUserApi members;
    @Resource private MemberLevelBenefitApi levels;
    @Resource private MemberBatchGiftApi gifts;
    @Resource private MemberGiftQueryApi giftQuery;
    @Resource private AppCouponUserService coupons;
    @Resource private DineItemSnapshotService accounting;
    @Resource private co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService attribution;
    @Resource private StoreOrderStatusService logs;
    @Resource private ObjectMapper json;
    @Resource @Lazy private DineOrderService dine;
    @Resource private KitchenPrintTaskService kitchenPrintTasks;
    @org.springframework.beans.factory.annotation.Value("${yshop.kitchen-print.enabled:false}")
    private boolean kitchenPrintEnabled;

    public static boolean enabled(StoreOrderDO order) { return order != null && Integer.valueOf(2).equals(order.getDineModel()); }

    public Map<String, Object> submit(Long member, Long operator, String channel, AppOrderParam req, Long target) {
        return submit(member, operator, channel, req, target, true);
    }

    public Map<String, Object> submit(Long member, Long operator, String channel, AppOrderParam req, Long target, boolean useGift) {
        validate(req);
        tables.lockTableGroup(req.getTableId());
        timingStage("table_lock_done");
        String digest;
        try {
            var tree = json.valueToTree(req);
            if ("staff".equals(channel)) ((com.fasterxml.jackson.databind.node.ObjectNode) tree).remove("tableSessionToken");
            String content = json.writeValueAsString(tree) + ":" + member + ":" + operator + ":" + channel + ":" + target;
            // 保留旧请求摘要；只有拒绝使用额度时追加标记，重试不能改变抵扣意愿。
            digest = DigestUtil.sha256Hex(content + (useGift ? "" : ":no-gift"));
        }
        catch (Exception ex) { throw invalid("请求内容无法核对"); }
        var previous = batches.selectOne(new LambdaQueryWrapper<DineOrderBatchDO>()
                .eq(DineOrderBatchDO::getRequestId, req.getRequestId()).last("FOR UPDATE"));
        if (previous != null) {
            if (!digest.equals(previous.getRequestHash()) || !Objects.equals(previous.getOperatorId(), operator)) throw invalid("请求编号已用于其他内容或身份");
            return result(previous);
        }
        timingStage("idempotency_checked");
        // 已成功的原请求即使遇到并桌关闭凭证，也只返回原结果；新写入仍须有效凭证。
        tables.validateAccess(req.getTableId(), req.getTableSessionToken());
        Long primaryTableId = primaryTable(req.getTableId());
        var table = tableService.validateForOrder(primaryTableId, Long.valueOf(req.getShopId()));
        var active = orders.selectList(new LambdaQueryWrapper<StoreOrderDO>().eq(StoreOrderDO::getTableId, table.getId())
                .eq(StoreOrderDO::getDineType, 1).eq(StoreOrderDO::getPaid, 0)
                .between(StoreOrderDO::getOrderState, 10, 60).last("FOR UPDATE"));
        timingStage("order_lock_done");
        if (active.stream().anyMatch(o -> !enabled(o))) throw invalid("本桌仍有旧版订单，请结清后重新开台使用合单点餐");
        if (active.size() > 1) throw invalid("本桌主订单异常，请联系管理员核对");
        StoreOrderDO order = active.isEmpty() ? null : active.get(0);
        if (target != null && (order == null || !target.equals(order.getId()))) throw invalid("原加单订单已结账或已变化，不能转为新消费");
        if (order != null && (order.getOrderState() >= 60 || DineSettlementGuard.locked(order))) throw invalid("本桌正在结账，暂不能加单");
        if (member != null && member > 0) {
            var user = members.getUser(member);
            if (user == null || !Integer.valueOf(0).equals(user.getStatus())) throw invalid("会员不存在或已停用");
        }
        List<StoreOrderCartInfoDO> lines = new ArrayList<>();
        List<OfflineOrderStockApi.Selection> selections = new ArrayList<>();
        BigDecimal amount = BigDecimal.ZERO;
        for (int i = 0; i < req.getProductId().size(); i++) {
            long productId = Long.parseLong(req.getProductId().get(i));
            int quantity = Integer.parseInt(req.getNumber().get(i));
            String spec = req.getSpec().get(i), sku = spec.replace('|', ',');
            var product = products.getById(productId);
            if (product == null || product.getShopId() == null || product.getShopId().longValue() != table.getShopId()) throw invalid("商品不属于本店");
            var price = prices.getOne(new LambdaQueryWrapper<StoreProductAttrValueDO>()
                    .eq(StoreProductAttrValueDO::getProductId, productId).eq(StoreProductAttrValueDO::getSku, sku));
            if (price == null || price.getPrice() == null || price.getPrice().signum() < 0) throw invalid("商品规格或价格无效");
            selections.add(new OfflineOrderStockApi.Selection(productId, spec, quantity, price.getPrice()));
            var line = StoreOrderCartInfoDO.builder().productId(productId).number(quantity).spec(spec).price(price.getPrice())
                    .title(product.getStoreName()).image(product.getImage()).cartId(0L).unique(IdUtil.simpleUUID()).isAfterSales(1)
                    .cartInfo(req.getItemRemark() != null && i < req.getItemRemark().size() ? req.getItemRemark().get(i) : "").build();
            lines.add(line); amount = amount.add(price.getPrice().multiply(BigDecimal.valueOf(quantity)));
        }
        timingStage("catalog_checked");
        var inventory = stock.lockAndValidate(selections);
        timingStage("stock_lock_done");
        if (order == null) {
            order = new StoreOrderDO(); order.setOrderId(IdUtil.getSnowflakeNextIdStr()); order.setDineType(1); order.setDineModel(2);
            order.setTableId(table.getId()); order.setTableCode(table.getTableCode()); order.setShopId(table.getShopId());
            // 会员属于批次，主单不能代表全桌顾客的会员身份。
            var shop = shops.getById(table.getShopId());
            if (shop == null) throw invalid("门店信息不可用");
            order.setShopName(shop.getName());
            order.setUid(0L); order.setServerId(operator > 0 ? operator : null); order.setOrderType("desk");
            order.setOrderState(20); order.setStateVersion(0); order.setPaid(0); order.setPayType("offline");
            order.setTotalPrice(BigDecimal.ZERO); order.setTotalNum(0); order.setPayPrice(BigDecimal.ZERO);
            order.setCost(BigDecimal.ZERO); order.setCreateTime(LocalDateTime.now());
            order.setTotalPostage(BigDecimal.ZERO); order.setPayPostage(BigDecimal.ZERO); order.setCouponId(0);
            order.setUseIntegral(BigDecimal.ZERO); order.setGainIntegral(BigDecimal.ZERO); order.setBackIntegral(BigDecimal.ZERO);
            order.setCouponPrice(BigDecimal.ZERO); order.setDeductionPrice(BigDecimal.ZERO); order.setGiftAmount(BigDecimal.ZERO);
            order.setVoucherAmount(BigDecimal.ZERO); order.setIsTimeout(false); order.setMark("");
            orders.insert(order);
            tables.refresh(table.getId(), false);
            order = orders.selectById(order.getId());
        }
        timingStage("order_written");
        var batch = new DineOrderBatchDO(); batch.setOrderId(order.getId());
        batch.setBatchNo(list(order.getId()).size()); batch.setRequestId(req.getRequestId()); batch.setRequestHash(digest);
        batch.setTableId(table.getId()); batch.setSessionHash(DigestUtil.sha256Hex(req.getTableSessionToken()));
        batch.setMemberId(member); batch.setOperatorId(operator); batch.setChannel(channel); batch.setRemark(req.getRemark());
        batch.setState(20); batch.setOriginalAmount(amount); batch.setCreateTime(LocalDateTime.now());
        BigDecimal rate = member != null && member > 0 ? levels.getDiscount(member) : BigDecimal.ONE;
        if (rate == null || rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) throw invalid("会员折扣配置异常");
        batch.setDiscountRate(rate); batch.setCouponAmount(BigDecimal.ZERO); batch.setGiftAmount(BigDecimal.ZERO); batch.setManualDiscount(BigDecimal.ZERO);
        BigDecimal discounted = amount.subtract(DinePayableAmount.memberDiscount(amount, rate));
        if (req.getCouponId() != null && !req.getCouponId().isBlank()) {
            var coupon = eligibleCoupon(member, req.getCouponId(), amount, true);
            batch.setCouponId(Integer.valueOf(req.getCouponId())); batch.setCouponAmount(coupon.getValue().min(discounted));
            coupon.setStatus(1); coupons.updateById(coupon);
        }
        batches.insert(batch);
        attribution.captureBatch(batch);
        if (useGift) batch.setGiftAmount(gifts.consume(member, order.getId(), batch.getId(), discounted.subtract(batch.getCouponAmount())));
        List<DineProductionDO> progresses = new ArrayList<>();
        for (var line : lines) {
            products.checkProductStock(member, line.getProductId(), line.getNumber(), line.getSpec().replace('|', ','));
            products.decProductStock(line.getNumber(), line.getProductId(), line.getSpec().replace('|', ','), 0L, "");
            line.setOid(order.getId()); line.setOrderId(order.getOrderId()); line.setBatchId(batch.getId()); items.insert(line);
            accounting.capture(line);
            var progress = new DineProductionDO(); progress.setOrderId(order.getId()); progress.setItemId(line.getId());
            progress.setProductId(line.getProductId()); progress.setSpec(line.getSpec()); progress.setMaking(0); progress.setReady(0); progress.setServed(0); progresses.add(progress);
        }
        production.insertBatch(progresses);
        timingStage("items_and_production_written");
        try {
            batch.setSubmittedItems(json.writeValueAsString(lines.stream().map(line -> new co.yixiang.yshop.module.order.api.dineorder.TableBillApi.Item(
                    line.getId(), line.getTitle(), line.getSpec(), line.getNumber(), line.getPrice(),
                    line.getPrice().multiply(BigDecimal.valueOf(line.getNumber())), line.getImage(), line.getCartInfo())).toList()));
        } catch (Exception ex) { throw invalid("原始点单记录保存失败，本次未下单"); }
        stock.requireConsumed(inventory);
        batches.updateById(batch);
        timingStage("stock_consumed_and_batch_written");
        if (kitchenPrintEnabled) kitchenPrintTasks.createFirst(order.getId(), batch.getId(), printSnapshot(order, batch, lines));
        refresh(order.getId(), operator);
        logs.create(operator, order.getId(), "DINE_BATCH_SUBMIT", "批次=" + batch.getId() + "；序号=" + batch.getBatchNo(), req.getRemark());
        logs.create(0L, order.getId(), "DINE_BATCH_AUTO_ACCEPT", "系统自动接单；批次=" + batch.getId(), null);
        sessions.attachSessionOrder(req.getTableSessionToken(), req.getTableId());
        timingStage("audit_and_session_written");
        var attributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attributes instanceof org.springframework.web.context.request.ServletRequestAttributes servlet) {
            Object trace = servlet.getRequest().getAttribute(co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace.HEADER);
            if (trace instanceof String traceId) servlet.getRequest().setAttribute(
                    co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace.ATTRIBUTE,
                    new co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace(traceId, order.getId(), order.getTableId(), batch.getId(), 0, 0));
        }
        dine.publishOrderSync(order.getId());
        timingStage("publish_registered");
        return result(batch);
    }

    private void timingStage(String stage) {
        var attributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof org.springframework.web.context.request.ServletRequestAttributes servlet)) return;
        Object trace = servlet.getRequest().getAttribute(co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace.HEADER);
        if (trace instanceof String traceId) org.slf4j.LoggerFactory.getLogger(getClass()).info(
                "ORDER_TIMING {\"stage\":\"{}\",\"traceId\":\"{}\",\"at\":{}}", stage, traceId, System.currentTimeMillis());
    }

    public Map<String, Object> previewBenefits(Long member, co.yixiang.yshop.module.order.controller.app.dineorder.DineBenefitOrderReqVO req) {
        validate(req);
        tables.lockTableGroup(req.getTableId());
        tables.validateAccess(req.getTableId(), req.getTableSessionToken());
        var table = tableService.validateForOrder(primaryTable(req.getTableId()), Long.valueOf(req.getShopId()));
        var user = members.getUser(member);
        if (user == null || !Integer.valueOf(0).equals(user.getStatus())) throw invalid("会员不存在或已停用");
        BigDecimal original = BigDecimal.ZERO;
        for (int i = 0; i < req.getProductId().size(); i++) {
            long productId = Long.parseLong(req.getProductId().get(i));
            var product = products.getById(productId);
            if (product == null || product.getShopId() == null || product.getShopId().longValue() != table.getShopId()) throw invalid("商品不属于本店");
            var price = prices.getOne(new LambdaQueryWrapper<StoreProductAttrValueDO>()
                    .eq(StoreProductAttrValueDO::getProductId, productId).eq(StoreProductAttrValueDO::getSku, req.getSpec().get(i).replace('|', ',')));
            if (price == null || price.getPrice() == null || price.getPrice().signum() < 0) throw invalid("商品规格或价格无效");
            original = original.add(price.getPrice().multiply(new BigDecimal(req.getNumber().get(i))));
        }
        BigDecimal rate = levels.getDiscount(member);
        if (rate == null || rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) throw invalid("会员折扣配置异常");
        BigDecimal discount = DinePayableAmount.memberDiscount(original, rate);
        BigDecimal coupon = BigDecimal.ZERO;
        if (req.getCouponId() != null && !req.getCouponId().isBlank()) {
            coupon = eligibleCoupon(member, req.getCouponId(), original, false).getValue().min(original.subtract(discount));
        }
        BigDecimal available = giftQuery.availableAmount(member);
        boolean useGift = Boolean.TRUE.equals(req.getUseGift());
        BigDecimal gift = useGift ? available.min(original.subtract(discount).subtract(coupon)) : BigDecimal.ZERO;
        return Map.of("originalAmount", original, "discountAmount", discount, "couponAmount", coupon,
                "availableGiftAmount", available, "giftAmount", gift, "payableAmount", original.subtract(discount).subtract(coupon).subtract(gift));
    }

    private co.yixiang.yshop.module.coupon.dal.dataobject.couponuser.CouponUserDO eligibleCoupon(Long member, String id, BigDecimal original, boolean lock) {
        var query = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<co.yixiang.yshop.module.coupon.dal.dataobject.couponuser.CouponUserDO>().eq("id", id);
        if (lock) query.last("FOR UPDATE");
        var coupon = coupons.getOne(query);
        if (coupon == null || member == null || member <= 0 || coupon.getUserId() == null || !Objects.equals(coupon.getUserId().longValue(), member)
                || coupon.getValue() == null || coupon.getValue().signum() < 0 || coupon.getLeast() == null
                || !Integer.valueOf(0).equals(coupon.getStatus()) || !Integer.valueOf(0).equals(coupon.getType())
                || coupon.getLeast().compareTo(original) > 0 || coupon.getStartTime() != null && coupon.getStartTime().isAfter(LocalDateTime.now())
                || coupon.getEndTime() != null && coupon.getEndTime().isBefore(LocalDateTime.now())) throw invalid("优惠券不可使用");
        return coupon;
    }

    public List<DineOrderBatchDO> list(Long orderId) {
        return batches.selectList(new LambdaQueryWrapper<DineOrderBatchDO>().eq(DineOrderBatchDO::getOrderId, orderId)
                .orderByAsc(DineOrderBatchDO::getBatchNo));
    }

    public Long memberOf(StoreOrderCartInfoDO item, StoreOrderDO order) {
        if (!enabled(order) || item.getBatchId() == null) return order.getUid();
        var batch = batches.selectById(item.getBatchId()); return batch == null ? 0L : batch.getMemberId();
    }

    public void initializeNewItem(StoreOrderCartInfoDO item) {
        var row = new DineProductionDO();
        row.setOrderId(item.getOid()); row.setItemId(item.getId()); row.setProductId(item.getProductId());
        row.setSpec(Objects.toString(item.getSpec(), "")); row.setMaking(0); row.setReady(0); row.setServed(0);
        production.insert(row);
    }

    public void refresh(Long id, Long operator) {
        var order = orders.selectById(id);
        if (!enabled(order)) return;
        tables.lockTableGroup(order.getTableId());
        order = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, id).last("FOR UPDATE"));
        if (Integer.valueOf(1).equals(order.getPaid()) || order.getOrderState() >= 60 || DineSettlementGuard.locked(order)) throw invalid("订单已进入结账，不能修改批次");
        var lines = items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getOid, id));
        var known = production.selectList(new LambdaQueryWrapper<DineProductionDO>().eq(DineProductionDO::getOrderId, id))
                .stream().map(DineProductionDO::getItemId).collect(Collectors.toSet());
        for (var item : lines) {
            if (item.getBatchId() != null && item.getNumber() > 0 && !known.contains(item.getId())) {
                var row = new DineProductionDO(); row.setOrderId(id); row.setItemId(item.getId()); row.setProductId(item.getProductId());
                row.setSpec(item.getSpec()); row.setMaking(0); row.setReady(0); production.insert(row);
            }
        }
        var counts = production.selectList(new LambdaQueryWrapper<DineProductionDO>().eq(DineProductionDO::getOrderId, id))
                .stream().collect(Collectors.toMap(DineProductionDO::getItemId, x -> x));
        BigDecimal total = BigDecimal.ZERO, discount = BigDecimal.ZERO, coupon = BigDecimal.ZERO, gift = BigDecimal.ZERO;
        int quantity = 0, state = 70;
        for (var batch : list(id)) {
            var valid = lines.stream().filter(x -> Objects.equals(x.getBatchId(), batch.getId()) && x.getNumber() > 0).toList();
            if (kitchenPrintEnabled && batch.getState() >= 20) {
                if (valid.isEmpty()) kitchenPrintTasks.cancelBatch(batch.getId());
                else kitchenPrintTasks.invalidateChanged(batch.getId(), printSnapshot(order, batch, valid));
            }
            BigDecimal original = valid.stream().map(x -> x.getPrice().multiply(BigDecimal.valueOf(x.getNumber()))).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal deduction = DinePayableAmount.memberDiscount(original, batch.getDiscountRate());
            BigDecimal manual = (batch.getManualDiscount() == null ? BigDecimal.ZERO : batch.getManualDiscount()).min(original.subtract(deduction));
            deduction = deduction.add(manual);
            BigDecimal voucher = batch.getCouponAmount().min(original.subtract(deduction));
            BigDecimal retained = gifts.retain(batch.getMemberId(), id, batch.getId(), original.subtract(deduction).subtract(voucher), operator);
            batch.setGiftAmount(retained); batch.setCouponAmount(voucher); batch.setManualDiscount(manual); batch.setPayableAmount(original.subtract(deduction).subtract(voucher).subtract(retained));
            if (valid.isEmpty()) {
                batch.setState(-10);
                if (batch.getCouponId() != null) {
                    var originalCoupon = coupons.getById(batch.getCouponId());
                    if (originalCoupon != null) { originalCoupon.setStatus(0); coupons.updateById(originalCoupon); }
                    batch.setCouponId(null);
                    batches.update(null, new LambdaUpdateWrapper<DineOrderBatchDO>().eq(DineOrderBatchDO::getId, batch.getId()).set(DineOrderBatchDO::getCouponId, null));
                }
            }
            else if (batch.getState() >= 20) {
                boolean ready = valid.stream().allMatch(x -> counts.containsKey(x.getId()) && counts.get(x.getId()).getReady() >= x.getNumber());
                boolean started = valid.stream().anyMatch(x -> counts.containsKey(x.getId()) && counts.get(x.getId()).getMaking() + counts.get(x.getId()).getReady() > 0);
                boolean served = valid.stream().allMatch(x -> x.getServedTime() != null
                        || counts.containsKey(x.getId()) && counts.get(x.getId()).getServed() != null
                        && counts.get(x.getId()).getServed() >= x.getNumber());
                batch.setState(served ? 50 : ready ? 40 : started ? 30 : 20);
            }
            if (batch.getState() > 0) state = Math.min(state, batch.getState());
            batches.updateById(batch); total = total.add(original); discount = discount.add(deduction);
            coupon = coupon.add(voucher); gift = gift.add(retained); quantity += valid.stream().mapToInt(StoreOrderCartInfoDO::getNumber).sum();
        }
        if (total.compareTo(new BigDecimal("999999.99")) > 0) throw invalid("本桌金额超过订单金额上限，请联系收银处理");
        if (quantity == 0) state = -10;
        orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, id)
                .set(StoreOrderDO::getTotalPrice, total).set(StoreOrderDO::getTotalNum, quantity)
                .set(StoreOrderDO::getDeductionPrice, discount).set(StoreOrderDO::getCouponPrice, coupon).set(StoreOrderDO::getGiftAmount, gift)
                .set(StoreOrderDO::getPayPrice, total.subtract(discount).subtract(coupon).subtract(gift))
                .set(StoreOrderDO::getOrderState, state).set(StoreOrderDO::getStateVersion, order.getStateVersion() + 1).set(StoreOrderDO::getIsTimeout, false));
        tables.refresh(order.getTableId(), quantity == 0);
    }

    public Map<String, Object> bindMember(Long id, Long batchId, Long member, int version, Long operator) {
        var order = orders.selectById(id);
        if (!enabled(order)) throw invalid("订单不支持批次会员绑定");
        tables.lockTableGroup(order.getTableId());
        order = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, id).last("FOR UPDATE"));
        var batch = batches.selectById(batchId);
        if (batch == null || !id.equals(batch.getOrderId())) throw invalid("批次不存在");
        if (Objects.equals(member, batch.getMemberId())) return Map.of("payableAmount", batch.getPayableAmount());
        if (order.getOrderState() < 10 || order.getOrderState() >= 60 || DineSettlementGuard.locked(order)
                || !Objects.equals(version, order.getStateVersion()) || batch.getState() < 10 || batch.getState() >= 60
                || batch.getMemberId() != null && batch.getMemberId() > 0) throw invalid("批次已绑定会员或已进入结账");
        var user = members.getUser(member);
        if (user == null || !Integer.valueOf(0).equals(user.getStatus())) throw invalid("会员不存在或已停用");
        var rate = levels.getDiscount(member);
        if (rate == null || rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) throw invalid("会员折扣配置异常");
        BigDecimal original = items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getBatchId, batchId))
                .stream().map(x -> x.getPrice().multiply(BigDecimal.valueOf(x.getNumber()))).reduce(BigDecimal.ZERO, BigDecimal::add);
        batch.setMemberId(member); batch.setDiscountRate(rate);
        BigDecimal maximum = original.subtract(DinePayableAmount.memberDiscount(original, rate))
                .subtract(batch.getCouponAmount()).subtract(batch.getManualDiscount() == null ? BigDecimal.ZERO : batch.getManualDiscount()).max(BigDecimal.ZERO);
        batch.setGiftAmount(gifts.consume(member, id, batchId, maximum)); attribution.captureBatch(batch); batches.updateById(batch);
        refresh(id, operator);
        logs.create(operator, id, "BIND_BATCH_MEMBER", "批次=" + batchId + "；会员=" + member, "仅应用本次点单批次权益");
        dine.publishOrderSync(id);
        return Map.of("payableAmount", batches.selectById(batchId).getPayableAmount());
    }

    public void restoreStock(StoreOrderCartInfoDO item) {
        var row = production.selectOne(DineProductionDO::getItemId, item.getId());
        int quantity = Math.max(0, item.getNumber() - (row == null ? 0 : row.getMaking() + row.getReady()));
        if (quantity > 0) products.incProductStock(quantity, item.getProductId(), item.getSpec().replace('|', ','), 0L, "");
    }

    public Long reprintKitchenTask(Long taskId, Long operator, String requestId, String reason) {
        if (!kitchenPrintEnabled || requestId == null || !requestId.matches("[A-Za-z0-9_-]{8,64}")
                || reason == null || reason.isBlank() || reason.length() > 200) throw invalid("补打请求或原因不合法");
        var original = kitchenPrintTasks.get(taskId);
        if (original == null) throw invalid("打印任务不存在");
        var order = orders.selectById(original.getOrderId());
        if (!enabled(order)) throw invalid("订单不支持批次打印");
        tables.lockTableGroup(order.getTableId());
        order = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, order.getId()).last("FOR UPDATE"));
        original = kitchenPrintTasks.get(taskId);
        if (original == null) throw invalid("打印任务不存在");
        var batch = batches.selectById(original.getBatchId());
        if (batch == null || !Objects.equals(batch.getOrderId(), order.getId()) || batch.getState() < 20 || batch.getState() >= 50)
            throw invalid("批次已取消或上桌，请人工处理");
        var current = items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                .eq(StoreOrderCartInfoDO::getBatchId, batch.getId()).gt(StoreOrderCartInfoDO::getNumber, 0));
        if (current.isEmpty()) throw invalid("批次没有有效商品");
        return kitchenPrintTasks.createReprint(original, operator, requestId, reason.trim(), printSnapshot(order, batch, current));
    }

    public void round(Long id, BigDecimal amount) {
        for (var batch : list(id)) {
            if (amount.signum() <= 0) break;
            BigDecimal delta = batch.getPayableAmount().min(amount);
            batch.setManualDiscount((batch.getManualDiscount() == null ? BigDecimal.ZERO : batch.getManualDiscount()).add(delta));
            batches.updateById(batch); amount = amount.subtract(delta);
        }
        if (amount.signum() != 0) throw invalid("抹零金额与批次不一致");
    }

    public void advance(StoreOrderDO order, Long batchId, int target, int expected, Long operator, String reason) {
        tables.lockTableGroup(order.getTableId());
        order = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, order.getId()).last("FOR UPDATE"));
        if (enabled(order) && batchId == null && target == 50 && order.getOrderState() == 60
                && Objects.equals(expected, order.getStateVersion()) && Integer.valueOf(0).equals(order.getPaid())
                && "offline".equals(order.getPayType()) && !DineSettlementGuard.locked(order)) {
            int changed = orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, order.getId())
                    .eq(StoreOrderDO::getStateVersion, expected).eq(StoreOrderDO::getPaid, 0).eq(StoreOrderDO::getOrderState, 60)
                    .set(StoreOrderDO::getOrderState, 50).set(StoreOrderDO::getStateVersion, expected + 1));
            if (changed != 1) throw invalid("订单已变化，请刷新后重试");
            logs.create(operator, order.getId(), "DINE_CHECKOUT_CANCEL", "撤销尚未收款的待结账状态", reason);
            tables.refresh(order.getTableId(), false); dine.publishOrderSync(order.getId()); return;
        }
        if (!enabled(order) || !Objects.equals(expected, order.getStateVersion()) || order.getOrderState() >= 60
                || order.getOrderState() < 10 || DineSettlementGuard.locked(order)) throw invalid("订单已变化，请刷新后重试");
        var selected = list(order.getId()).stream().filter(b -> batchId == null || batchId.equals(b.getId())).toList();
        if (selected.isEmpty()) throw invalid("点单批次不存在");
        if (target == 60) {
            if (order.getOrderState() != 50) throw invalid("仍有酒水未上桌");
            orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, order.getId())
                    .set(StoreOrderDO::getOrderState, 60).set(StoreOrderDO::getStateVersion, expected + 1));
        } else {
            if (target == -10 && selected.stream().anyMatch(b -> b.getState() > 20)) throw invalid("已有批次开始制作，请逐项处理退菜");
            if (!List.of(20, 50, -10).contains(target)) throw invalid("批次状态操作不合法");
            boolean changed = false;
            for (var batch : selected) {
                if (target == 20 && batch.getState() == 10) {
                    if (kitchenPrintEnabled) {
                        var current = items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                                .eq(StoreOrderCartInfoDO::getBatchId, batch.getId()).gt(StoreOrderCartInfoDO::getNumber, 0)
                                .orderByAsc(StoreOrderCartInfoDO::getId));
                        kitchenPrintTasks.createFirst(order.getId(), batch.getId(), printSnapshot(order, batch, current));
                    }
                    batch.setState(20); changed = true;
                }
                else if (target == 50 && batch.getState() == 40) {
                    batch.setState(50); batch.setServedTime(LocalDateTime.now()); changed = true;
                    for (var line : items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                            .eq(StoreOrderCartInfoDO::getBatchId, batch.getId()).gt(StoreOrderCartInfoDO::getNumber, 0))) {
                        var progress = production.selectOne(DineProductionDO::getItemId, line.getId());
                        if (progress != null) {
                            String remaining = progress.getServed() == null ? "历史数量待核对" : String.valueOf(line.getNumber() - progress.getServed());
                            logs.create(operator, order.getId(), "DINE_SERVE_BATCH_ITEM", "明细=" + line.getId() + "；整批确认前待核对数量=" + remaining, reason);
                            production.update(null, new LambdaUpdateWrapper<DineProductionDO>().eq(DineProductionDO::getId, progress.getId())
                                    .set(DineProductionDO::getServed, line.getNumber()));
                        }
                    }
                    items.update(null, new LambdaUpdateWrapper<StoreOrderCartInfoDO>()
                            .eq(StoreOrderCartInfoDO::getBatchId, batch.getId()).gt(StoreOrderCartInfoDO::getNumber, 0)
                            .isNull(StoreOrderCartInfoDO::getServedTime).set(StoreOrderCartInfoDO::getServedTime, batch.getServedTime()));
                }
                else if (target == -10 && (batch.getState() == 10 || batch.getState() == 20)) {
                    if (reason == null || reason.isBlank()) throw invalid("取消原因必填");
                    if (kitchenPrintEnabled && batch.getState() == 20) kitchenPrintTasks.cancelBatch(batch.getId());
                    memberDrinks.returnForCancellation(order.getId(), batch.getId());
                    for (var item : items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getBatchId, batch.getId()).gt(StoreOrderCartInfoDO::getNumber, 0))) {
                        products.incProductStock(item.getNumber(), item.getProductId(), item.getSpec().replace('|', ','), 0L, "");
                        items.updateById(StoreOrderCartInfoDO.builder().id(item.getId()).number(0).build());
                    }
                    batch.setState(-10); changed = true;
                } else if (batchId != null && batch.getState() > 0) throw invalid("该批次不能执行此操作");
                batches.updateById(batch);
            }
            if (!changed) throw invalid("没有可执行该操作的批次");
            refresh(order.getId(), operator);
        }
        if (target == 60) logs.create(operator, order.getId(), "DINE_STATE", "状态推进至 60", reason);
        logs.create(operator, order.getId(), "DINE_BATCH_STATE", "批次=" + batchId + "；状态=" + target, reason);
        tables.refresh(order.getTableId(), target == -10); dine.publishOrderSync(order.getId());
    }

    private Map<String, Object> result(DineOrderBatchDO batch) {
        var order = orders.selectById(batch.getOrderId());
        return Map.of("orderId", order.getOrderId(), "batchId", batch.getId(), "batchNo", batch.getBatchNo());
    }
    private String printSnapshot(StoreOrderDO order, DineOrderBatchDO batch, List<StoreOrderCartInfoDO> lines) {
        var ordered = lines.stream().sorted(Comparator.comparing(StoreOrderCartInfoDO::getId)).toList();
        var snapshot = new LinkedHashMap<String, Object>();
        snapshot.put("tableCode", order.getTableCode()); snapshot.put("batchNo", batch.getBatchNo());
        snapshot.put("remark", batch.getRemark());
        snapshot.put("items", ordered.stream().map(line -> {
            var item = new LinkedHashMap<String, Object>();
            item.put("title", line.getTitle()); item.put("spec", line.getSpec());
            item.put("quantity", line.getNumber()); item.put("remark", line.getCartInfo());
            return item;
        }).toList());
        try { return json.writeValueAsString(snapshot); }
        catch (Exception ex) { throw invalid("后厨小票内容保存失败"); }
    }
    private void validate(AppOrderParam req) {
        if (req.getTableId() == null || req.getShopId() == null || req.getTableSessionToken() == null
                || req.getRequestId() == null || !req.getRequestId().matches("[A-Za-z0-9_-]{8,64}")
                || req.getProductId() == null || req.getProductId().isEmpty() || req.getProductId().size() > 100
                || req.getNumber() == null || req.getSpec() == null || req.getProductId().size() != req.getNumber().size()
                || req.getProductId().size() != req.getSpec().size() || req.getRemark() != null && req.getRemark().length() > 200) throw invalid("点单参数不完整");
        try {
            if (Long.parseLong(req.getShopId()) <= 0) throw invalid("店铺参数不合法");
            for (int i = 0; i < req.getProductId().size(); i++) {
                int n = Integer.parseInt(req.getNumber().get(i));
                if (Long.parseLong(req.getProductId().get(i)) <= 0 || n <= 0 || n > 1000
                        || req.getSpec().get(i) == null || req.getSpec().get(i).isBlank()
                        || req.getItemRemark() != null && i < req.getItemRemark().size() && req.getItemRemark().get(i) != null && req.getItemRemark().get(i).length() > 200) throw invalid("商品参数不合法");
            }
        } catch (NumberFormatException ex) { throw invalid("商品参数不合法"); }
    }
    private Long primaryTable(Long tableId) {
        Long resolved = tables.resolvePrimaryTableId(tableId);
        return resolved == null ? tableId : resolved;
    }
    private ServiceException invalid(String text) { return new ServiceException(409, text); }
}
