package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.WorkPayrollRow;
import co.yixiang.yshop.module.order.dal.mysql.accounting.DineReportingMapper;
import co.yixiang.yshop.module.order.service.accounting.DineSalesReportService;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WorkPayrollReportService {
    private final WorkAttendanceService attendance;
    private final DineReportingMapper reporting;
    private final StaffShopScope staffScope;
    public record Result(@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate startDate,
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate endDate,
            boolean enabled, @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer.class) LocalDateTime effectiveFrom, Long shopId,
            List<WorkPayrollRow> daily, List<WorkPayrollRow> monthly, long unknownUnitQuantity, long legacyQuantity) {}

    public Result report(ReportQueryVO query) {
        if (query.getProductId() != null || query.getCategoryId() != null || query.getTableId() != null || query.getServerId() != null)
            throw new ServiceException(400, "工资仅支持门店和营业日筛选");
        Long shop = staffScope.resolve(query.getShopId());
        var rule = new BusinessDayRule("06:00"); var range = DineSalesReportService.range(query, rule);
        var policy = attendance.policy(shop);
        if (policy == null) return new Result(range[0], range[1], false, null, shop, List.of(), List.of(), 0, 0);
        var events = reporting.output(shop, range[0], range[1]).stream()
                .filter(e -> !e.getCompletedTime().isBefore(policy.getEffectiveFrom())).toList();
        long unknown = events.stream().filter(e -> e.getUnitName() == null || e.getUnitName().isBlank())
                .mapToLong(e -> e.getQuantity()).sum();
        long legacy = events.stream().filter(e -> !"06:00".equals(e.getDayStart())).mapToLong(e -> e.getQuantity()).sum();
        var daily = WorkPayrollCalculator.daily(attendance.list(query), events, range[0], range[1], policy.getEffectiveFrom());
        return new Result(range[0], range[1], true, policy.getEffectiveFrom(), shop, daily, WorkPayrollCalculator.monthly(daily), unknown, legacy);
    }
}
