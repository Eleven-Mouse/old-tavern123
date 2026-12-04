package co.yixiang.yshop.module.order.service.salary;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.time.YearMonth;

/** Quartz 任务；建议每天凌晨执行，参数可指定 yyyy-MM 用于补算。 */
@Component("bartenderSalaryJob")
public class BartenderSalaryJob implements JobHandler {

    @Resource private BartenderSalaryService bartenderSalaryService;

    @Override
    public String execute(String param) {
        YearMonth month = param == null || param.isBlank() ? YearMonth.now() : YearMonth.parse(param);
        bartenderSalaryService.recalculate(month);
        return "已重算主调薪酬：" + month;
    }
}
