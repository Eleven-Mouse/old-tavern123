package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import java.util.LinkedHashMap;
import java.util.Map;

/** 仅对主动采样的成功下单响应附加诊断字段，不改业务参数和幂等摘要。 */
@RestControllerAdvice(assignableTypes = DineBatchController.class)
public class OrderTimingResponseAdvice implements ResponseBodyAdvice<Object> {
    @Override
    public boolean supports(MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) { return true; }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter method, MediaType media,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest request, ServerHttpResponse response) {
        if (!(request instanceof ServletServerHttpRequest servlet) || !(body instanceof CommonResult<?> result)
                || result.getCode() != 0 || !(result.getData() instanceof Map<?, ?> data)) return body;
        Object trace = servlet.getServletRequest().getAttribute(OrderTimingTrace.HEADER);
        if (!(trace instanceof String)) return body;
        Map<Object, Object> copy = new LinkedHashMap<>(data);
        Object timing = servlet.getServletRequest().getAttribute(OrderTimingTrace.ATTRIBUTE);
        copy.put("_orderTiming", timing instanceof OrderTimingTrace committed && committed.committedAt() > 0
                ? committed : Map.of("traceId", trace, "replayed", true));
        return CommonResult.success(copy);
    }
}
