package co.yixiang.yshop.module.order.service.salary;

import java.time.YearMonth;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface BartenderSalaryService {

    void recalculate(YearMonth month);

    List<Map<String, Object>> getMonth(YearMonth month, Long shopId);

    List<Map<String, Object>> getDaily(LocalDate startDate, LocalDate endDate, Long shopId);

}
