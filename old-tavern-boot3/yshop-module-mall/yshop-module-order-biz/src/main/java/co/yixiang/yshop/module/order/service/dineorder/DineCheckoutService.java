package co.yixiang.yshop.module.order.service.dineorder;

import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.framework.common.enums.PayIdEnum;
import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineCheckoutReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.enums.DineOrderStateEnum;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.egzosn.pay.spring.boot.core.PayServiceManager;
import com.egzosn.pay.spring.boot.core.bean.MerchantPayOrder;
import com.egzosn.pay.common.api.PayService;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static co.yixiang.yshop.module.order.enums.ErrorCodeConstants.DINE_ORDER_SETTLEMENT_INVALID;
import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
@RequiredArgsConstructor
@Slf4j
public class DineCheckoutService {
    private final TableRuntimeApi tableRuntime;
    private final StoreOrderMapper orders;
    private final DineOrderService dineOrders;
    private final StoreOrderStatusService logs;
    private final OperationReminderApi reminders;
    private final WebSocketSenderApi websocket;
    private final PlatformTransactionManager transactionManager;
    private final DinePaymentGateway gateway;
    @Resource private PayServiceManager payments;
    @Resource private WxMaService wxMaService;

    public BigDecimal previewAmount(DineCheckoutReqVO req) {
        StoreOrderDO order = findOrder(req);
        return order.getPayableAmount() != null && (Integer.valueOf(1).equals(order.getPaid())
                || DineOrderStateEnum.WAIT_SETTLEMENT.getValue().equals(order.getOrderState())
                && order.getPayType() != null && order.getPayType().startsWith("online_pending_"))
                ? order.getPayableAmount() : DinePayableAmount.of(order);
    }

    @Transactional(rollbackFor = Exception.class)
    public void requestOffline(DineCheckoutReqVO req) {
        StoreOrderDO order = getOrder(req);
        tableRuntime.lockTables(java.util.List.of(req.getTableId()));
        order = getOrder(req);
        if (DineOrderStateEnum.WAIT_SETTLEMENT.getValue().equals(order.getOrderState())
                && "offline".equals(order.getPayType())) return;
        if (!DineOrderStateEnum.SERVED.getValue().equals(order.getOrderState())) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        int changed = orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, order.getId()).eq(StoreOrderDO::getStateVersion, order.getStateVersion())
                .eq(StoreOrderDO::getOrderState, DineOrderStateEnum.SERVED.getValue())
                .set(StoreOrderDO::getOrderState, DineOrderStateEnum.WAIT_SETTLEMENT.getValue())
                .set(StoreOrderDO::getStateVersion, order.getStateVersion() + 1)
                .set(StoreOrderDO::getPayType, "offline"));
        if (changed == 0) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        notifyOffline(order);
    }

    private void notifyOffline(StoreOrderDO order) {
        tableRuntime.refresh(order.getTableId(), false);
        logs.create(0L, order.getId(), "OFFLINE_PAYMENT_REQUEST", "顾客呼叫服务员展示收款码", null);
        reminders.createOrReopen(order.getShopId(), order.getId(), "PAYMENT_ASSISTANCE", "顾客请求线下结账",
                "桌台 " + order.getTableCode() + " 请求服务员展示收款码");
        Long shopId = order.getShopId();
        Long orderId = order.getId();
        String tableCode = order.getTableCode();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                websocket.sendObject(UserTypeEnum.ADMIN.getValue(), "operation-alert", Map.of(
                        "shopId", shopId, "orderId", orderId, "title", "顾客请求线下结账",
                        "message", "桌台 " + tableCode + " 请求服务员展示收款码"));
            }
        });
        dineOrders.publishOrderSync(order.getId());
    }

    public Map<String, Object> startOnline(DineCheckoutReqVO req) {
        gateway.requireOnlinePaymentEnabled();
        if (!"weixin".equals(req.getPayType()) && !"alipay".equals(req.getPayType())) {
            throw new ServiceException(400, "请选择微信或支付宝支付");
        }
        if (!("mini".equals(req.getPlatform()) && "weixin".equals(req.getPayType()))
                && !"h5".equals(req.getPlatform())) {
            throw new ServiceException(400, "当前平台不支持该支付方式");
        }
        tableRuntime.validateAccess(req.getTableId(), req.getTableSessionToken());
        String channel = "weixin".equals(req.getPayType()) ?
                ("mini".equals(req.getPlatform()) ? PayIdEnum.WX_MINIAPP.getValue() : PayIdEnum.WX_WECHAT.getValue())
                : PayIdEnum.ALI_H5.getValue();
        try {
            if (payments.cast(channel, PayService.class) == null) throw new IllegalStateException();
        } catch (RuntimeException e) {
            throw new ServiceException(400, "该线上支付方式尚未配置，请选择线下支付");
        }
        String openid = null;
        if ("mini".equals(req.getPlatform())) {
            if (req.getWxCode() == null || req.getWxCode().isBlank()) throw new ServiceException(400, "微信登录凭证不能为空");
            try {
                openid = wxMaService.getUserService().getSessionInfo(req.getWxCode()).getOpenid();
            } catch (Exception e) {
                throw new ServiceException(400, "微信登录失效，请重试");
            }
        }
        PaymentAttempt attempt = new TransactionTemplate(transactionManager).execute(status -> prepareOnline(req, channel));
        if (attempt == null) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        MerchantPayOrder payOrder = new MerchantPayOrder(channel,
                "mini".equals(req.getPlatform()) ? "JSAPI" : "weixin".equals(req.getPayType()) ? "MWEB" : "WAP",
                "堂食订单", "堂食订单", attempt.payable(), attempt.orderNo());
        if (openid != null) payOrder.setOpenid(openid);
        Map<String, Object> result = new LinkedHashMap<>();
        if ("alipay".equals(req.getPayType())) {
            result.put("tradeType", "WAP"); result.put("data", payments.toPay(payOrder));
        } else {
            result.put("tradeType", "mini".equals(req.getPlatform()) ? "JSAPI" : "MWEB");
            Map<String, Object> data = payments.getOrderInfo(payOrder);
            result.put("data", "mini".equals(req.getPlatform()) ? data : data.get("mweb_url"));
        }
        return result;
    }

    private PaymentAttempt prepareOnline(DineCheckoutReqVO req, String channel) {
        StoreOrderDO order = getOrder(req);
        tableRuntime.lockTables(java.util.List.of(req.getTableId()));
        order = getOrder(req);
        String pendingType = "online_pending_" + req.getPayType();
        boolean retry = DineOrderStateEnum.WAIT_SETTLEMENT.getValue().equals(order.getOrderState())
                && pendingType.equals(order.getPayType());
        if (!retry && !DineOrderStateEnum.SERVED.getValue().equals(order.getOrderState())) {
            throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        }
        if (retry && !channel.equals(order.getOnlinePayChannel())) {
            throw new ServiceException(400, "请在原支付平台重试，或先关闭线上支付后转线下");
        }
        BigDecimal payable = retry ? order.getPayableAmount() : DinePayableAmount.of(order);
        if (payable == null || payable.signum() <= 0) throw new ServiceException(400, "当前应付金额为零，请联系服务员结账");
        if (!retry) {
            int changed = orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                    .eq(StoreOrderDO::getId, order.getId()).eq(StoreOrderDO::getStateVersion, order.getStateVersion())
                    .eq(StoreOrderDO::getOrderState, DineOrderStateEnum.SERVED.getValue())
                    .set(StoreOrderDO::getOrderState, DineOrderStateEnum.WAIT_SETTLEMENT.getValue())
                    .set(StoreOrderDO::getStateVersion, order.getStateVersion() + 1)
                    .set(StoreOrderDO::getPayType, pendingType)
                    .set(StoreOrderDO::getOnlinePayChannel, channel)
                    .set(StoreOrderDO::getOnlinePaySessionHash, DigestUtil.sha256Hex(req.getTableSessionToken()))
                    .set(StoreOrderDO::getPayableAmount, payable).set(StoreOrderDO::getPayPrice, payable));
            if (changed == 0) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
            tableRuntime.refresh(req.getTableId(), false);
            logs.create(0L, order.getId(), "ONLINE_PAYMENT_REQUEST", "顾客选择" + req.getPayType() + "支付，应付=" + payable, null);
            dineOrders.publishOrderSync(order.getId());
        }
        return new PaymentAttempt(order.getOrderId(), payable);
    }

    private record PaymentAttempt(String orderNo, BigDecimal payable) {}

    public Map<String, String> reconcile(DineCheckoutReqVO req, boolean switchOffline) {
        StoreOrderDO order = findReconcileOrder(req);
        if (Integer.valueOf(1).equals(order.getPaid())) return result("SETTLED", "订单已结账");
        if ("offline".equals(order.getPayType()) && Integer.valueOf(60).equals(order.getOrderState())) {
            return result("OFFLINE", "已呼叫服务员");
        }
        if (!Integer.valueOf(60).equals(order.getOrderState()) || order.getPayType() == null
                || !order.getPayType().startsWith("online_pending_")) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        DinePaymentGateway.Result queried = querySafely(order);
        boolean closeAccepted = false;
        if ((queried.state() == DinePaymentGateway.State.UNPAID
                || queried.state() == DinePaymentGateway.State.NOT_FOUND) && switchOffline) {
            // 订单不存在时无需关单；复查一次防统一下单仍在途。
            if (queried.state() == DinePaymentGateway.State.UNPAID) {
                try { closeAccepted = gateway.close(order); } catch (RuntimeException e) {
                    // 关单超时仍需查单：渠道可能已完成关单，也可能已收款。
                    log.warn("堂食支付关单未确认，orderId={}, channel={}, errorType={}",
                            order.getOrderId(), order.getOnlinePayChannel(), e.getClass().getSimpleName());
                }
            }
            queried = querySafely(order);
        }
        if (queried.state() == DinePaymentGateway.State.PAID) {
            String payType = order.getPayType().substring("online_pending_".length());
            dineOrders.confirmOnlinePayment(order.getOrderId(), payType, queried.amount());
            return result("SETTLED", "支付已到账，订单已结账");
        }
        if (queried.state() == DinePaymentGateway.State.CLOSED
                || queried.state() == DinePaymentGateway.State.CLOSED_UNVERIFIED && closeAccepted
                // 首查与复查均为订单不存在，仅转线下时放行；普通查单保持待确认。
                || queried.state() == DinePaymentGateway.State.NOT_FOUND && switchOffline) {
            if (!switchOffline) return result("CLOSED", "线上支付已关闭，可选择线下支付");
            return new TransactionTemplate(transactionManager).execute(status -> switchToOffline(req, order));
        }
        if (queried.state() == DinePaymentGateway.State.CLOSED_UNVERIFIED) {
            return result("PENDING", "支付宝交易已关闭，但无法确认是否发生退款，请联系服务员核实");
        }
        return result("PENDING", "尚未确认到账或关单，请稍后查询；确认关闭前不能转线下");
    }

    private DinePaymentGateway.Result querySafely(StoreOrderDO order) {
        try { return gateway.query(order); } catch (RuntimeException e) {
            log.warn("堂食支付查单未确认，orderId={}, channel={}, errorType={}",
                    order.getOrderId(), order.getOnlinePayChannel(), e.getClass().getSimpleName());
            return new DinePaymentGateway.Result(DinePaymentGateway.State.UNKNOWN, null);
        }
    }

    private Map<String, String> switchToOffline(DineCheckoutReqVO req, StoreOrderDO original) {
        tableRuntime.lockTables(java.util.List.of(req.getTableId()));
        StoreOrderDO current = findReconcileOrder(req);
        if (Integer.valueOf(1).equals(current.getPaid())) return result("SETTLED", "订单已结账");
        if ("offline".equals(current.getPayType()) && Integer.valueOf(60).equals(current.getOrderState())) {
            return result("OFFLINE", "已呼叫服务员");
        }
        int changed = orders.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, current.getId()).eq(StoreOrderDO::getStateVersion, original.getStateVersion())
                .eq(StoreOrderDO::getOrderState, 60).eq(StoreOrderDO::getPaid, 0)
                .eq(StoreOrderDO::getPayType, original.getPayType())
                .eq(StoreOrderDO::getOnlinePayChannel, original.getOnlinePayChannel())
                .set(StoreOrderDO::getPayType, "offline").set(StoreOrderDO::getStateVersion, original.getStateVersion() + 1));
        if (changed == 0) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        logs.create(0L, current.getId(), "ONLINE_PAYMENT_CLOSED", "渠道确认线上交易已关闭，转线下支付", null);
        notifyOffline(current);
        return result("OFFLINE", "线上支付已关闭，已呼叫服务员");
    }

    private static Map<String, String> result(String status, String message) {
        return Map.of("status", status, "message", message);
    }

    private StoreOrderDO getOrder(DineCheckoutReqVO req) {
        StoreOrderDO order = findOrder(req);
        if (Integer.valueOf(1).equals(order.getPaid())) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        return order;
    }

    private StoreOrderDO findOrder(DineCheckoutReqVO req) {
        tableRuntime.validateAccess(req.getTableId(), req.getTableSessionToken());
        return findByIdentity(req);
    }

    private StoreOrderDO findReconcileOrder(DineCheckoutReqVO req) {
        StoreOrderDO order = findByIdentity(req);
        try {
            tableRuntime.validateAccess(req.getTableId(), req.getTableSessionToken());
        } catch (ServiceException e) {
            // 支付完成会清台，使桌台令牌失效；原付款凭证只能继续核对这一笔订单。
            if (req.getTableSessionToken() == null || order.getOnlinePaySessionHash() == null
                    || !order.getOnlinePaySessionHash().equals(DigestUtil.sha256Hex(req.getTableSessionToken()))) throw e;
        }
        return order;
    }

    private StoreOrderDO findByIdentity(DineCheckoutReqVO req) {
        StoreOrderDO order = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getOrderId, req.getOrderId()).eq(StoreOrderDO::getTableId, req.getTableId())
                .eq(StoreOrderDO::getDineType, 1));
        if (order == null) throw exception(DINE_ORDER_SETTLEMENT_INVALID);
        DineSettlementGuard.requireSingle(order);
        return order;
    }

}
