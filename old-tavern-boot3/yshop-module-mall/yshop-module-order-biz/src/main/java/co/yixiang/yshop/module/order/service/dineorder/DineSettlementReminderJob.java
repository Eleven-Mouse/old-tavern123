package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 在后台任务中心配置为每分钟执行，参数为待结账提醒分钟数。 */
@Component("dineSettlementReminderJob")
public class DineSettlementReminderJob implements JobHandler {
    @Resource private DineOrderService dineOrderService;

    @Override
    public String execute(String param) {
        int timeoutMinutes = 15;
        try { if (param != null && !param.isBlank()) timeoutMinutes = Integer.parseInt(param); } catch (NumberFormatException ignored) { }
        return "发送待结账提醒 " + dineOrderService.remindWaitSettlementOrders(timeoutMinutes) + " 条";
    }
}
