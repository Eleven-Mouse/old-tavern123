package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.enums.PayIdEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import com.egzosn.pay.spring.boot.core.PayServiceManager;
import com.egzosn.pay.spring.boot.core.bean.MerchantQueryOrder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

import java.math.BigDecimal;
import java.util.Map;

/** 只把渠道明确返回的已支付、已关闭状态用于本地结账决策。 */
@Component
@RequiredArgsConstructor
public class DinePaymentGateway {
    private final PayServiceManager payments;

    @Value("${yshop.trade.order.online-payment-enabled:false}")
    private boolean onlinePaymentEnabled;

    public void requireOnlinePaymentEnabled() {
        if (!onlinePaymentEnabled) {
            throw new ServiceException(400, "当前仅支持商户码线下收款，请联系服务员结账");
        }
    }

    /** NOT_FOUND 表示签名验真后渠道明确返回订单不存在；商户配置一致时等价于从未生成预支付单，不可能已收款。 */
    public enum State { PAID, UNPAID, CLOSED, CLOSED_UNVERIFIED, NOT_FOUND, UNKNOWN }
    public record Result(State state, BigDecimal amount) {}

    public Result query(StoreOrderDO order) {
        MerchantQueryOrder query = queryOrder(order, "QUERY");
        Map<String, Object> response = payments.query(query);
        if (response == null || response.get("sign") == null) return unknown();
        // egzosn 对 result_code=FAIL 的响应一律拒绝验签并记异常日志，须先于 verify 判断；
        // 订单不存在不含金额、仅用于排除收款可能，响应经 HTTPS 直连微信获取，转线下仍需复查并人工收款。
        if ("online_pending_weixin".equals(order.getPayType())
                && "FAIL".equals(response.get("result_code"))
                && "ORDERNOTEXIST".equals(response.get("err_code"))) return new Result(State.NOT_FOUND, null);
        if (!payments.verify(query.getDetailsId(), response)) return unknown();
        if ("online_pending_weixin".equals(order.getPayType())) {
            if (!"SUCCESS".equals(response.get("return_code"))
                    || !"SUCCESS".equals(response.get("result_code"))
                    || !order.getOrderId().equals(response.get("out_trade_no"))) return unknown();
            String state = String.valueOf(response.get("trade_state"));
            return switch (state) {
                case "SUCCESS" -> new Result(State.PAID, amount(response.get("total_fee")).movePointLeft(2));
                case "NOTPAY" -> new Result(State.UNPAID, null);
                case "CLOSED" -> new Result(State.CLOSED, null);
                default -> unknown();
            };
        }
        Map<?, ?> data = aliResponse(response, "alipay_trade_query_response");
        if (!"10000".equals(data.get("code")) || !order.getOrderId().equals(data.get("out_trade_no"))) return unknown();
        return switch (String.valueOf(data.get("trade_status"))) {
            case "TRADE_SUCCESS", "TRADE_FINISHED" -> new Result(State.PAID, amount(data.get("total_amount")));
            case "WAIT_BUYER_PAY" -> new Result(State.UNPAID, null);
            // 支付宝关闭也可能表示全额退款，不能仅凭该状态认定从未收款。
            case "TRADE_CLOSED" -> data.get("send_pay_date") == null ? new Result(State.CLOSED_UNVERIFIED, null) : unknown();
            default -> unknown();
        };
    }

    public boolean close(StoreOrderDO order) {
        // 关单响应可能丢失，调用方必须再次查单确认 CLOSED，不能仅凭本次调用成功转线下。
        MerchantQueryOrder query = queryOrder(order, "CLOSE");
        Map<String, Object> response = payments.close(query);
        if (response == null || response.get("sign") == null
                || !payments.verify(query.getDetailsId(), response)) return false;
        if ("online_pending_weixin".equals(order.getPayType())) {
            return "SUCCESS".equals(response.get("return_code")) && "SUCCESS".equals(response.get("result_code"));
        }
        Map<?, ?> data = aliResponse(response, "alipay_trade_close_response");
        return "10000".equals(data.get("code")) && order.getOrderId().equals(data.get("out_trade_no"));
    }

    private MerchantQueryOrder queryOrder(StoreOrderDO order, String operation) {
        String channel = order.getOnlinePayChannel();
        boolean valid = "online_pending_weixin".equals(order.getPayType())
                && (PayIdEnum.WX_MINIAPP.getValue().equals(channel) || PayIdEnum.WX_WECHAT.getValue().equals(channel))
                || "online_pending_alipay".equals(order.getPayType()) && PayIdEnum.ALI_H5.getValue().equals(channel);
        if (!valid) throw new ServiceException(400, "支付渠道信息缺失或不匹配，请联系服务员核实");
        MerchantQueryOrder query = new MerchantQueryOrder();
        query.setDetailsId(channel);
        query.setOutTradeNo(order.getOrderId());
        query.setWayTrade(operation);
        return query;
    }

    private static Map<?, ?> aliResponse(Map<String, Object> response, String key) {
        return response != null && response.get(key) instanceof Map<?, ?> data ? data : Map.of();
    }

    private static BigDecimal amount(Object value) {
        if (value == null) throw new ServiceException(400, "支付渠道未返回金额，请稍后查询");
        return new BigDecimal(value.toString());
    }

    private static Result unknown() { return new Result(State.UNKNOWN, null); }
}
