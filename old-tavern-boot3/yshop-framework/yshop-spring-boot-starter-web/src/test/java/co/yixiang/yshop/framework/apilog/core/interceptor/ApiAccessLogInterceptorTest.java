package co.yixiang.yshop.framework.apilog.core.interceptor;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import co.yixiang.yshop.framework.apilog.core.annotation.ApiAccessLog;
import co.yixiang.yshop.framework.common.util.spring.SpringUtils;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApiAccessLogInterceptorTest {
    static class Handler {
        @ApiAccessLog(requestEnable = false) public void sensitive() {}
    }

    @Test
    void disabledRequestLoggingHidesBodyInNonProduction() throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(ApiAccessLogInterceptor.class);
        var appender = new ListAppender<ILoggingEvent>(); appender.start(); logger.addAppender(appender);
        try (var spring = mockStatic(SpringUtils.class)) {
            spring.when(SpringUtils::isProd).thenReturn(false);
            var request = new MockHttpServletRequest("POST", "/worker/report");
            request.setContentType("application/json"); request.setContent("{\"token\":\"dummy-secret\"}".getBytes());
            var handler = new HandlerMethod(new Handler(), Handler.class.getMethod("sensitive"));
            assertTrue(new ApiAccessLogInterceptor().preHandle(request, new MockHttpServletResponse(), handler));
            assertTrue(appender.list.stream().anyMatch(event -> event.getFormattedMessage().contains("参数已隐藏")));
            assertTrue(appender.list.stream().noneMatch(event -> event.getFormattedMessage().contains("dummy-secret")));
        } finally { logger.detachAppender(appender); appender.stop(); }
    }
}
