package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import com.egzosn.pay.spring.boot.core.PayServiceManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DinePaymentGatewayTest {
    @Mock private PayServiceManager payments;
    @InjectMocks private DinePaymentGateway gateway;

    @BeforeEach
    void verifyResponses() { lenient().when(payments.verify(anyString(), anyMap())).thenReturn(true); }

    private StoreOrderDO order(String payType, String channel) {
        return StoreOrderDO.builder().orderId("D1").payType(payType).onlinePayChannel(channel).build();
    }

    @Test
    void wechatPaid_shouldConvertFenAndQueryOriginalChannel() {
        when(payments.query(any())).thenReturn(Map.of("sign", "verified", "return_code", "SUCCESS", "result_code", "SUCCESS",
                "out_trade_no", "D1", "trade_state", "SUCCESS", "total_fee", "2800"));
        DinePaymentGateway.Result result = gateway.query(order("online_pending_weixin", "wx_miniapp"));
        assertEquals(DinePaymentGateway.State.PAID, result.state());
        assertEquals(new BigDecimal("28.00"), result.amount());
        verify(payments).query(argThat(query -> "wx_miniapp".equals(query.getDetailsId())
                && "D1".equals(query.getOutTradeNo()) && "QUERY".equals(query.getWayTrade())));
    }

    @Test
    void wechatUnpaidAndClosed_shouldRemainDistinct() {
        when(payments.query(any())).thenReturn(
                Map.of("sign", "verified", "return_code", "SUCCESS", "result_code", "SUCCESS", "out_trade_no", "D1", "trade_state", "NOTPAY"),
                Map.of("sign", "verified", "return_code", "SUCCESS", "result_code", "SUCCESS", "out_trade_no", "D1", "trade_state", "CLOSED"));
        StoreOrderDO order = order("online_pending_weixin", "wx_wechat");
        assertEquals(DinePaymentGateway.State.UNPAID, gateway.query(order).state());
        assertEquals(DinePaymentGateway.State.CLOSED, gateway.query(order).state());
    }

    @Test
    void wechatOrderNotExistWithValidSign_shouldReturnNotFound() {
        when(payments.query(any())).thenReturn(Map.of("sign", "verified", "return_code", "SUCCESS",
                "result_code", "FAIL", "err_code", "ORDERNOTEXIST", "err_code_des", "订单不存在"));
        assertEquals(DinePaymentGateway.State.NOT_FOUND, gateway.query(order("online_pending_weixin", "wx_miniapp")).state());
    }

    @Test
    void wechatOrderNotExistShouldBypassEgzosnVerifyRefusal() {
        // egzosn 对 result_code=FAIL 的响应不做验签、固定返回 false，订单不存在判断须先于 verify。
        when(payments.query(any())).thenReturn(Map.of("sign", "present", "return_code", "SUCCESS",
                "result_code", "FAIL", "err_code", "ORDERNOTEXIST"));
        assertEquals(DinePaymentGateway.State.NOT_FOUND, gateway.query(order("online_pending_weixin", "wx_miniapp")).state());
        verify(payments, never()).verify(anyString(), anyMap());
    }

    @Test
    void wechatOtherFailure_shouldRemainUnknown() {
        when(payments.query(any())).thenReturn(Map.of("sign", "verified", "return_code", "SUCCESS",
                "result_code", "FAIL", "err_code", "SYSTEMERROR"));
        assertEquals(DinePaymentGateway.State.UNKNOWN, gateway.query(order("online_pending_weixin", "wx_miniapp")).state());
    }

    @Test
    void aliPaid_shouldReadNestedSdkResponse() {
        when(payments.query(any())).thenReturn(Map.of("sign", "verified", "alipay_trade_query_response", Map.of(
                "code", "10000", "out_trade_no", "D1", "trade_status", "TRADE_SUCCESS", "total_amount", "28.00")));
        assertEquals(new DinePaymentGateway.Result(DinePaymentGateway.State.PAID, new BigDecimal("28.00")),
                gateway.query(order("online_pending_alipay", "ali_h5")));
    }

    @Test
    void missingTradeOrWrongOrder_shouldNeverBeConsideredClosed() {
        when(payments.query(any())).thenReturn(
                Map.of("sign", "verified", "alipay_trade_query_response", Map.of("code", "40004", "sub_code", "ACQ.TRADE_NOT_EXIST")),
                Map.of("sign", "verified", "alipay_trade_query_response", Map.of("code", "10000", "out_trade_no", "OTHER", "trade_status", "TRADE_CLOSED")));
        StoreOrderDO order = order("online_pending_alipay", "ali_h5");
        assertEquals(DinePaymentGateway.State.UNKNOWN, gateway.query(order).state());
        assertEquals(DinePaymentGateway.State.UNKNOWN, gateway.query(order).state());
    }

    @Test
    void missingOrMismatchedChannel_shouldNotContactProvider() {
        assertThrows(ServiceException.class, () -> gateway.query(order("online_pending_weixin", null)));
        assertThrows(ServiceException.class, () -> gateway.close(order("online_pending_weixin", "ali_h5")));
        verifyNoInteractions(payments);
    }

    @Test
    void close_shouldUseOriginalMerchantAndOrder() {
        when(payments.close(any())).thenReturn(Map.of("sign", "verified", "alipay_trade_close_response", Map.of(
                "code", "10000", "out_trade_no", "D1")));
        assertTrue(gateway.close(order("online_pending_alipay", "ali_h5")));
        verify(payments).close(argThat(query -> "ali_h5".equals(query.getDetailsId())
                && "D1".equals(query.getOutTradeNo()) && "CLOSE".equals(query.getWayTrade())));
    }

    @Test
    void invalidSignature_shouldNotTrustPaidState() {
        when(payments.query(any())).thenReturn(Map.of("sign", "invalid", "return_code", "SUCCESS", "result_code", "SUCCESS",
                "out_trade_no", "D1", "trade_state", "SUCCESS", "total_fee", "2800"));
        when(payments.verify(anyString(), anyMap())).thenReturn(false);
        assertEquals(DinePaymentGateway.State.UNKNOWN, gateway.query(order("online_pending_weixin", "wx_miniapp")).state());
    }

    @Test
    void aliClosedAfterPayment_shouldRequireManualReconciliation() {
        when(payments.query(any())).thenReturn(Map.of("sign", "verified", "alipay_trade_query_response", Map.of(
                "code", "10000", "out_trade_no", "D1", "trade_status", "TRADE_CLOSED", "send_pay_date", "2026-10-19 10:00:00")));
        assertEquals(DinePaymentGateway.State.UNKNOWN, gateway.query(order("online_pending_alipay", "ali_h5")).state());
    }

    @Test
    void aliClosedWithoutPaymentDate_shouldStillRequireProofOfUnpaidClosure() {
        when(payments.query(any())).thenReturn(Map.of("sign", "verified", "alipay_trade_query_response", Map.of(
                "code", "10000", "out_trade_no", "D1", "trade_status", "TRADE_CLOSED")));
        assertEquals(DinePaymentGateway.State.CLOSED_UNVERIFIED, gateway.query(order("online_pending_alipay", "ali_h5")).state());
    }
}
