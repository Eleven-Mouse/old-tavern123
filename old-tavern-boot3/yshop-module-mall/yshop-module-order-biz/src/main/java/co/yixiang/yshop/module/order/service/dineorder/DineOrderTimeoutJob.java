package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** Quartz 任务；在后台任务中心配置为每分钟执行，参数可传超时分钟数。 */
@Component("dineOrderTimeoutJob")
public class DineOrderTimeoutJob implements JobHandler {
    @Resource private DineOrderService dineOrderService;

    @Override
    public String execute(String param) {
        int timeoutMinutes = 15;
        if (param != null && !param.isBlank()) {
            try { timeoutMinutes = Integer.parseInt(param); } catch (NumberFormatException ignored) { }
        }
        return "标记超时堂食订单 " + dineOrderService.markTimeoutOrders(timeoutMinutes) + " 条";
    }
}
