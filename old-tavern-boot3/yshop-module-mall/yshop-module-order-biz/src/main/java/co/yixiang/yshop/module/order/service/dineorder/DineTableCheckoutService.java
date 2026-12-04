package co.yixiang.yshop.module.order.service.dineorder;

import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.framework.common.enums.PayIdEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineTableCheckoutReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.settlement.DineSettlementDO;
import co.yixiang.yshop.module.order.dal.dataobject.settlement.DineSettlementLineDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.settlement.DineSettlementMapper;
import co.yixiang.yshop.module.order.dal.mysql.settlement.DineSettlementLineMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import co.yixiang.yshop.module.store.api.table.TableBillContextApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.egzosn.pay.common.api.PayService;
import com.egzosn.pay.spring.boot.core.PayServiceManager;
import com.egzosn.pay.spring.boot.core.bean.MerchantPayOrder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/** 一笔商户交易对应本次开台的多笔订单；渠道调用不占用数据库锁。 */
@Service
@RequiredArgsConstructor
public class DineTableCheckoutService {
    private final DineSettlementMapper settlements;
    private final DineSettlementLineMapper lines;
    private final StoreOrderMapper orders;
    private final TableRuntimeApi tables;
    private final TableBillContextApi contexts;
    private final DineTableBillService bills;
    private final DineOrderService dineOrders;
    private final StoreOrderStatusService logs;
    private final OperationReminderApi reminders;
    private final DinePaymentGateway gateway;
    private final PayServiceManager payments;
    private final WxMaService wx;
    private final PlatformTransactionManager transactions;
    @jakarta.annotation.Resource private ConsumptionLotteryReceiptService lotteryReceipts;

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> preview(Long tableId, String token) {
        tables.lockTableGroup(tableId);
        tables.validateAccess(tableId, token);
        var context = contexts.current(tableId);
        var batch = currentOrders(context);
        var active = active(context.tableId());
        String reason = reason(batch);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bill", bills.getCurrentBill(tableId));
        result.put("snapshot", snapshot(batch));
        result.put("canSettle", active == null && reason.isEmpty());
        result.put("reason", reason);
        result.put("settlement", active == null ? null : describe(active));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> offline(DineTableCheckoutReqVO req) {
        return describe(reserve(req, "offline", null));
    }

    public Map<String, Object> online(DineTableCheckoutReqVO req) {
        gateway.requireOnlinePaymentEnabled();
        String channel = channel(req);
        try {
            if (payments.cast(channel, PayService.class) == null) throw new IllegalStateException();
        } catch (RuntimeException e) {
            throw invalid("该线上支付方式尚未配置，请选择线下结账");
        }
        String openid = null;
        if ("mini".equals(req.getPlatform())) {
            if (req.getWxCode() == null || req.getWxCode().isBlank()) throw invalid("微信登录凭证不能为空");
            try { openid = wx.getUserService().getSessionInfo(req.getWxCode()).getOpenid(); }
            catch (Exception e) { throw invalid("微信登录失效，请重试"); }
        }
        DineSettlementDO head = new TransactionTemplate(transactions).execute(s -> reserve(req, req.getPayType(), channel));
        if (head == null) throw invalid("结算单创建失败，请刷新账单");
        Map<String, Object> result = new LinkedHashMap<>(describe(head));
        if (!"ONLINE_PENDING".equals(head.getStatus())) return result;
        String trade = "mini".equals(req.getPlatform()) ? "JSAPI" : "weixin".equals(req.getPayType()) ? "MWEB" : "WAP";
        MerchantPayOrder order = new MerchantPayOrder(channel, trade, "本桌账单", "本桌账单", head.getAmount(), head.getSettlementNo());
        if (openid != null) order.setOpenid(openid);
        // 已持久化结算号；渠道超时也必须保留待确认状态，不能直接解锁重收。
        result.put("tradeType", trade);
        if ("WAP".equals(trade)) result.put("data", payments.toPay(order));
        else {
            Map<String, Object> data = payments.getOrderInfo(order);
            result.put("data", "JSAPI".equals(trade) ? data : data.get("mweb_url"));
        }
        return result;
    }

    DineSettlementDO reserve(DineTableCheckoutReqVO req, String type, String channel) {
        if (req.getRequestId() == null || req.getRequestId().isBlank()) throw invalid("缺少结账请求编号");
        tables.lockTableGroup(req.getTableId());
        tables.validateAccess(req.getTableId(), req.getTableSessionToken());
        var context = contexts.current(req.getTableId());
        DineSettlementDO previous = settlements.selectOne(DineSettlementDO::getRequestId, req.getRequestId());
        if (previous != null) {
            authorize(previous, req);
            if (!Objects.equals(previous.getTableSessionId(), context.sessionId())
                    || !Objects.equals(previous.getPayType(), type) || !Objects.equals(previous.getChannel(), channel))
                throw invalid("本次请求已用于其他结算，请刷新账单");
            return previous;
        }
        if (active(context.tableId()) != null) throw invalid("本桌已有结账正在进行，请查看付款进度");
        var batch = currentOrders(context);
        String reason = reason(batch);
        if (!reason.isEmpty()) throw invalid(reason);
        if (!snapshot(batch).equals(req.getSnapshot())) throw invalid("账单已变化，请刷新并重新确认金额");
        BigDecimal amount = batch.stream().map(DinePayableAmount::of).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        if (!"offline".equals(type) && amount.signum() <= 0) throw invalid("本桌应付为零，请选择线下结账由服务员确认");
        DineSettlementDO head = new DineSettlementDO();
        head.setSettlementNo("TB" + UUID.randomUUID().toString().replace("-", "").substring(0, 28));
        head.setRequestId(req.getRequestId()); head.setShopId(context.shopId()); head.setTableId(context.tableId());
        head.setTableSessionId(context.sessionId()); head.setSessionHash(DigestUtil.sha256Hex(req.getTableSessionToken()));
        head.setActiveKey(context.tableId() + ":" + context.sessionId()); head.setAmount(amount);
        head.setStatus("offline".equals(type) ? "OFFLINE_PENDING" : "ONLINE_PENDING");
        head.setPayType(type); head.setChannel(channel);
        settlements.insert(head);
        for (StoreOrderDO order : batch) {
            BigDecimal allocated = DinePayableAmount.of(order).setScale(2);
            int version = order.getStateVersion() + 1;
            int changed = orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                    .eq(StoreOrderDO::getId, order.getId()).eq(StoreOrderDO::getStateVersion, order.getStateVersion())
                    .eq(StoreOrderDO::getPaid, 0).in(StoreOrderDO::getOrderState, List.of(50, 60))
                    .set(StoreOrderDO::getOrderState, 60).set(StoreOrderDO::getStateVersion, version)
                    .set(StoreOrderDO::getPayType, marker(type)).set(StoreOrderDO::getPayableAmount, allocated)
                    .set(StoreOrderDO::getOnlinePayChannel, channel).set(StoreOrderDO::getOnlinePaySessionHash, head.getSessionHash()));
            if (changed != 1) throw invalid("订单已变化，请刷新账单");
            DineSettlementLineDO line = new DineSettlementLineDO();
            line.setSettlementId(head.getId()); line.setOrderId(order.getId()); line.setOrderVersion(version); line.setAmount(allocated);
            lines.insert(line);
            logs.create(0L, order.getId(), "TABLE_CHECKOUT_REQUEST", "整桌结算=" + head.getSettlementNo() + "；本笔应收=" + allocated, null);
            dineOrders.publishOrderSync(order.getId());
        }
        tables.refresh(head.getTableId(), false);
        if ("offline".equals(type)) remind(head);
        return head;
    }

    public Map<String, Object> reconcile(DineTableCheckoutReqVO req, boolean switchOffline) {
        DineSettlementDO head = find(req);
        // 转线下须校验当前开台；查询仍允许原令牌读取已结清的历史结果。
        if (switchOffline || !owns(head, req)) authorizeCurrentTable(head, req);
        if (!"ONLINE_PENDING".equals(head.getStatus())) return describe(head);
        StoreOrderDO payment = paymentOrder(head);
        DinePaymentGateway.Result result = query(payment);
        boolean closeAccepted = false;
        if (switchOffline && (result.state() == DinePaymentGateway.State.UNPAID
                || result.state() == DinePaymentGateway.State.NOT_FOUND)) {
            // 订单不存在时无需关单；复查一次防统一下单仍在途。
            if (result.state() == DinePaymentGateway.State.UNPAID) {
                try { closeAccepted = gateway.close(payment); } catch (RuntimeException ignored) { }
            }
            result = query(payment);
        }
        if (result.state() == DinePaymentGateway.State.PAID) {
            BigDecimal amount = result.amount();
            return new TransactionTemplate(transactions).execute(s -> {
                DineSettlementDO current = lock(head);
                paid(current, head.getPayType(), amount, 0L);
                return describe(current);
            });
        }
        boolean closed = result.state() == DinePaymentGateway.State.CLOSED
                || result.state() == DinePaymentGateway.State.CLOSED_UNVERIFIED && closeAccepted
                // 首查与复查均为订单不存在，仅转线下时放行；普通查单保持待确认。
                || result.state() == DinePaymentGateway.State.NOT_FOUND && switchOffline;
        if (!closed) {
            Map<String, Object> pending = new LinkedHashMap<>(describe(head));
            pending.put("message", "尚未确认到账或关闭，请稍后查询；请勿重复付款");
            return pending;
        }
        return new TransactionTemplate(transactions).execute(s -> {
            DineSettlementDO current = lock(head);
            if (!"ONLINE_PENDING".equals(current.getStatus())) return describe(current);
            changePending(current, switchOffline);
            return describe(current);
        });
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> cancelOffline(DineTableCheckoutReqVO req) {
        DineSettlementDO head = find(req);
        authorize(head, req);
        head = lock(head);
        if ("CLOSED".equals(head.getStatus())) return describe(head);
        if (!"OFFLINE_PENDING".equals(head.getStatus())) throw invalid("仅可撤销尚未收款的线下结账");
        changePending(head, false);
        return describe(head);
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmOnline(String number, String payType, BigDecimal amount) {
        DineSettlementDO head = byNumber(number);
        if (head == null) throw invalid("整桌结算单不存在");
        paid(lock(head), payType, amount, 0L);
    }

    /** 保留后台整桌确认接口，按冻结的版本与金额核对本次结算。 */
    @Transactional(rollbackFor = Exception.class)
    public boolean confirmOfflineIfActive(Long tableId, Long operator, Map<Long, Integer> expected) {
        tables.lockTableGroup(tableId);
        Long primaryTableId = tables.resolvePrimaryTableId(tableId);
        if (primaryTableId == null) primaryTableId = tableId;
        DineSettlementDO head = active(primaryTableId);
        if (head == null) return false;
        if (!"OFFLINE_PENDING".equals(head.getStatus())) throw invalid("本桌线上付款结果待确认，不能线下收款");
        var detail = allocations(head);
        Map<Long, Integer> versions = new HashMap<>();
        detail.forEach(line -> versions.put(line.getOrderId(), line.getOrderVersion()));
        if (!versions.equals(expected)) throw invalid("结算明细已变化，请重新核对");
        paid(head, "offline", head.getAmount(), operator);
        return true;
    }

    void paid(DineSettlementDO head, String type, BigDecimal amount, Long operator) {
        if (!Objects.equals(type, head.getPayType()) || amount == null || head.getAmount().compareTo(amount) != 0)
            throw invalid("支付渠道或到账金额与结算单不符，请核实");
        if ("PAID".equals(head.getStatus())) return;
        if (!("offline".equals(type) ? "OFFLINE_PENDING" : "ONLINE_PENDING").equals(head.getStatus()))
            throw invalid("本结算单不可确认收款");
        var detail = allocations(head);
        if (detail.isEmpty() || detail.stream().map(DineSettlementLineDO::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                .compareTo(head.getAmount()) != 0) throw invalid("结算分配不完整，请联系管理员");
        LocalDateTime now = LocalDateTime.now().withNano(0);
        for (var line : detail) {
            int changed = orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                    .eq(StoreOrderDO::getId, line.getOrderId()).eq(StoreOrderDO::getTableId, head.getTableId())
                    .eq(StoreOrderDO::getTableSessionId, head.getTableSessionId())
                    .eq(StoreOrderDO::getStateVersion, line.getOrderVersion()).eq(StoreOrderDO::getPaid, 0)
                    .eq(StoreOrderDO::getOrderState, 60).eq(StoreOrderDO::getPayType, marker(type))
                    .set(StoreOrderDO::getOrderState, 70).set(StoreOrderDO::getPaid, 1)
                    .set(StoreOrderDO::getStateVersion, line.getOrderVersion() + 1)
                    .set(StoreOrderDO::getPayType, type).set(StoreOrderDO::getPayPrice, line.getAmount())
                    .set(StoreOrderDO::getPayableAmount, line.getAmount()).set(StoreOrderDO::getPayTime, now)
                    .set("offline".equals(type), StoreOrderDO::getPayOfflineTime, now)
                    .set("offline".equals(type), StoreOrderDO::getPayOfflineOperatorId, operator));
            if (changed != 1) throw invalid("结算订单状态冲突，请联系管理员核实到账");
            StoreOrderDO settled = orders.selectById(line.getOrderId());
            if (DineBatchService.enabled(settled)) lotteryReceipts.capture(settled, line.getAmount(), now);
            logs.create(operator, line.getOrderId(), "TABLE_PAYMENT", "整桌结算=" + head.getSettlementNo() + "；渠道=" + type + "；分配=" + line.getAmount(), null);
            reminders.closeByOrder(line.getOrderId(), "PAYMENT_ASSISTANCE");
            reminders.closeByOrder(line.getOrderId(), "WAIT_SETTLEMENT");
            dineOrders.publishOrderSync(line.getOrderId());
        }
        head.setStatus("PAID"); head.setActiveKey(null); head.setPaidTime(now); head.setOperatorId(operator);
        settlements.updateById(head);
        tables.markSettled(head.getTableId());
    }

    private void changePending(DineSettlementDO head, boolean offline) {
        for (var line : allocations(head)) {
            int changed = orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                    .eq(StoreOrderDO::getId, line.getOrderId()).eq(StoreOrderDO::getStateVersion, line.getOrderVersion())
                    .eq(StoreOrderDO::getPaid, 0).eq(StoreOrderDO::getPayType, marker(head.getPayType()))
                    .set(StoreOrderDO::getStateVersion, line.getOrderVersion() + 1)
                    .set(StoreOrderDO::getOrderState, offline ? 60 : 50)
                    .set(StoreOrderDO::getPayType, offline ? marker("offline") : "offline")
                    .set(StoreOrderDO::getOnlinePayChannel, null));
            if (changed != 1) throw invalid("订单已变化，暂不能切换结账方式");
            line.setOrderVersion(line.getOrderVersion() + 1); lines.updateById(line);
            logs.create(0L, line.getOrderId(), "TABLE_CHECKOUT_CHANGE", "结算=" + head.getSettlementNo() + (offline ? "；已确认线上关闭，转线下" : "；结算已撤销"), null);
            reminders.closeByOrder(line.getOrderId(), "PAYMENT_ASSISTANCE");
            dineOrders.publishOrderSync(line.getOrderId());
        }
        head.setStatus(offline ? "OFFLINE_PENDING" : "CLOSED");
        if (offline) head.setPayType("offline"); else head.setActiveKey(null);
        settlements.updateById(head);
        tables.refresh(head.getTableId(), false);
        if (offline) remind(head);
    }

    private void remind(DineSettlementDO head) {
        var first = allocations(head).get(0);
        reminders.createOrReopen(head.getShopId(), first.getOrderId(), "PAYMENT_ASSISTANCE", "顾客请求整桌结账",
                "本桌应收 " + head.getAmount() + " 元；结算单 " + head.getSettlementNo());
    }

    private List<StoreOrderDO> currentOrders(TableBillContextApi.Context context) {
        if (context.sessionId() == null) return List.of();
        return orders.selectList(new LambdaQueryWrapper<StoreOrderDO>().eq(StoreOrderDO::getTableId, context.tableId())
                .eq(StoreOrderDO::getShopId, context.shopId()).eq(StoreOrderDO::getTableSessionId, context.sessionId())
                .eq(StoreOrderDO::getDineType, 1).eq(StoreOrderDO::getPaid, 0)
                .between(StoreOrderDO::getOrderState, 10, 60).orderByAsc(StoreOrderDO::getId));
    }

    static String reason(List<StoreOrderDO> batch) {
        if (batch.isEmpty()) return "本桌暂无待付订单";
        if (batch.stream().anyMatch(DineSettlementGuard::locked)) return "已有付款待确认，请先处理原付款";
        if (batch.stream().anyMatch(order -> !List.of(50, 60).contains(order.getOrderState()))) return "仍有酒水未上桌，可继续点单或联系服务员";
        return "";
    }

    static String snapshot(List<StoreOrderDO> batch) {
        return DigestUtil.sha256Hex(batch.stream().map(order -> order.getId() + ":" + order.getStateVersion() + ":" + DinePayableAmount.of(order).toPlainString()).reduce("", (a, b) -> a + "|" + b));
    }

    private DineSettlementDO active(Long tableId) {
        return settlements.selectOne(new LambdaQueryWrapper<DineSettlementDO>().eq(DineSettlementDO::getTableId, tableId)
                .in(DineSettlementDO::getStatus, List.of("ONLINE_PENDING", "OFFLINE_PENDING")));
    }

    private List<DineSettlementLineDO> allocations(DineSettlementDO head) {
        return lines.selectList(new LambdaQueryWrapper<DineSettlementLineDO>().eq(DineSettlementLineDO::getSettlementId, head.getId()).orderByAsc(DineSettlementLineDO::getOrderId).last("FOR UPDATE"));
    }

    private DineSettlementDO byNumber(String number) { return settlements.selectOne(DineSettlementDO::getSettlementNo, number); }

    private DineSettlementDO find(DineTableCheckoutReqVO req) {
        if (req.getSettlementNo() == null || req.getSettlementNo().isBlank()) throw invalid("缺少结算单号");
        DineSettlementDO head = byNumber(req.getSettlementNo());
        if (head == null) throw invalid("结算单不存在");
        return head;
    }

    private void authorizeCurrentTable(DineSettlementDO head, DineTableCheckoutReqVO req) {
        new TransactionTemplate(transactions).executeWithoutResult(s -> {
            tables.lockTableGroup(req.getTableId());
            tables.validateAccess(req.getTableId(), req.getTableSessionToken());
            var context = contexts.current(req.getTableId());
            if (head.getTableSessionId() == null || !Objects.equals(head.getTableSessionId(), context.sessionId())
                    || !Objects.equals(head.getShopId(), context.shopId())) throw invalid("无权查看此结算单");
        });
    }

    private void authorize(DineSettlementDO head, DineTableCheckoutReqVO req) {
        if (!owns(head, req)) throw invalid("无权查看此结算单");
    }

    private boolean owns(DineSettlementDO head, DineTableCheckoutReqVO req) {
        if (req.getTableSessionToken() == null) return false;
        if (Objects.equals(head.getTableId(), req.getTableId())
                && Objects.equals(head.getSessionHash(), DigestUtil.sha256Hex(req.getTableSessionToken()))) return true;
        var context = contexts.billContextByToken(req.getTableId(), req.getTableSessionToken());
        return context != null && Objects.equals(head.getTableId(), context.tableId())
                && Objects.equals(head.getTableSessionId(), context.sessionId())
                && Objects.equals(head.getSessionHash(), DigestUtil.sha256Hex(req.getTableSessionToken()));
    }

    private DineSettlementDO lock(DineSettlementDO head) {
        tables.lockTableGroup(head.getTableId());
        return settlements.selectOne(new LambdaQueryWrapper<DineSettlementDO>().eq(DineSettlementDO::getId, head.getId()).last("FOR UPDATE"));
    }

    private DinePaymentGateway.Result query(StoreOrderDO order) {
        try { return gateway.query(order); }
        catch (RuntimeException e) { return new DinePaymentGateway.Result(DinePaymentGateway.State.UNKNOWN, null); }
    }

    static StoreOrderDO paymentOrder(DineSettlementDO head) {
        return StoreOrderDO.builder().orderId(head.getSettlementNo()).payType("online_pending_" + head.getPayType())
                .onlinePayChannel(head.getChannel()).build();
    }

    private static String marker(String type) { return "offline".equals(type) ? "table_checkout_offline" : "online_pending_table_" + type; }

    private static Map<String, Object> describe(DineSettlementDO head) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("settlementNo", head.getSettlementNo()); result.put("status", head.getStatus());
        result.put("amount", head.getAmount()); result.put("payType", head.getPayType()); result.put("channel", head.getChannel());
        return result;
    }

    private static String channel(DineTableCheckoutReqVO req) {
        if (!List.of("weixin", "alipay").contains(req.getPayType() == null ? "" : req.getPayType())) throw invalid("请选择微信或支付宝");
        if ("mini".equals(req.getPlatform()) && "weixin".equals(req.getPayType())) return PayIdEnum.WX_MINIAPP.getValue();
        if (!"h5".equals(req.getPlatform())) throw invalid("当前平台不支持此支付方式");
        return "weixin".equals(req.getPayType()) ? PayIdEnum.WX_WECHAT.getValue() : PayIdEnum.ALI_H5.getValue();
    }

    private static ServiceException invalid(String message) { return new ServiceException(409, message); }
}
