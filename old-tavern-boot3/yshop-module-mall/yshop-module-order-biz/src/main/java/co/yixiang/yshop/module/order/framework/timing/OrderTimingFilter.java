package co.yixiang.yshop.module.order.framework.timing;

import co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

@Slf4j
@Component
public class OrderTimingFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String trace = request.getHeader(OrderTimingTrace.HEADER);
        boolean traced = "POST".equals(request.getMethod())
                && request.getRequestURI().matches("/app-api/dine-order/v2/(submit|guest/submit|submit-with-benefits)")
                && trace != null && trace.matches("[A-Za-z0-9-]{8,80}");
        long start = System.nanoTime();
        if (traced) {
            request.setAttribute(OrderTimingTrace.HEADER, trace);
            log.info("ORDER_TIMING {\"stage\":\"server_received\",\"traceId\":\"{}\",\"at\":{}}", trace, System.currentTimeMillis());
        }
        try {
            chain.doFilter(request, response);
        } finally {
            if (traced) log.info("ORDER_TIMING {\"stage\":\"server_response\",\"traceId\":\"{}\",\"at\":{},\"durationMs\":{},\"httpStatus\":{}}",
                    trace, System.currentTimeMillis(), (System.nanoTime() - start) / 1_000_000, response.getStatus());
        }
    }
}
