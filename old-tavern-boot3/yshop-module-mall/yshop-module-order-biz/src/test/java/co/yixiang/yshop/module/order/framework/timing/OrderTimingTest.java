package co.yixiang.yshop.module.order.framework.timing;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.app.dineorder.OrderTimingController;
import co.yixiang.yshop.module.order.controller.app.dineorder.OrderTimingResponseAdvice;
import co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace;
import org.junit.jupiter.api.Test;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class OrderTimingTest {
    @Test
    void samplingHeaderIsOptionalValidatedAndDoesNotChangeBodyOrIdempotencyInput() throws Exception {
        var filter = new OrderTimingFilter();
        var request = new MockHttpServletRequest("POST", "/app-api/dine-order/v2/guest/submit");
        request.addHeader(OrderTimingTrace.HEADER, "sample-12345678");
        var calls = new AtomicInteger();
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            calls.incrementAndGet();
            assertEquals("sample-12345678", req.getAttribute(OrderTimingTrace.HEADER));
        });
        assertEquals(1, calls.get());
        var invalid = new MockHttpServletRequest("POST", "/app-api/dine-order/v2/submit");
        invalid.addHeader(OrderTimingTrace.HEADER, "bad\nvalue");
        filter.doFilter(invalid, new MockHttpServletResponse(), (req, res) -> assertNull(req.getAttribute(OrderTimingTrace.HEADER)));
    }

    @Test
    void tracedResponseAddsOnlyCommittedMetadataAndPreservesImmutableBusinessResult() {
        var advice = new OrderTimingResponseAdvice();
        var request = new MockHttpServletRequest();
        var body = CommonResult.success(Map.of("orderId", "business-number", "batchId", 9L));
        assertSame(body, advice.beforeBodyWrite(body, null, null, null, new ServletServerHttpRequest(request), null));
        request.setAttribute(OrderTimingTrace.HEADER, "sample-12345678");
        var committed = new OrderTimingTrace("sample-12345678", 3L, 2L, 9L, 100L, 0L);
        request.setAttribute(OrderTimingTrace.ATTRIBUTE, committed);
        var traced = (CommonResult<?>) advice.beforeBodyWrite(body, null, null, null, new ServletServerHttpRequest(request), null);
        assertEquals(committed, ((Map<?, ?>) traced.getData()).get("_orderTiming"));
        assertFalse(body.getData().containsKey("_orderTiming"));
        request.removeAttribute(OrderTimingTrace.ATTRIBUTE);
        var replayed = (CommonResult<?>) advice.beforeBodyWrite(body, null, null, null, new ServletServerHttpRequest(request), null);
        assertEquals(true, ((Map<?, ?>) ((Map<?, ?>) replayed.getData()).get("_orderTiming")).get("replayed"));
    }

    @Test
    void clockIsUncachedAndTraceTimestampsAreImmutable() {
        var response = new MockHttpServletResponse();
        assertTrue(new OrderTimingController().clock(response).getData().get("serverAt") > 0);
        assertEquals("no-store", response.getHeader("Cache-Control"));
        var trace = new OrderTimingTrace("sample-12345678", 3L, 2L, 9L, 0, 0);
        var committed = trace.committed();
        assertEquals(0, trace.committedAt());
        assertTrue(committed.sending().sentAt() >= committed.committedAt());
    }
}
