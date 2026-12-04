package co.yixiang.yshop.module.order.service.accounting;

import com.fasterxml.jackson.annotation.JsonFormat;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.admin.reporting.PayrollRow;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.dal.mysql.accounting.DineReportingMapper;
import co.yixiang.yshop.module.store.api.setting.StoreBusinessDayApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

/** 按门店、员工、营业月分别试算；原已存工资表及历史发薪结果不覆盖。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DinePayrollReportService {
    private final DineReportingMapper mapper;
    private final StoreBusinessDayApi businessDays;
    private final StaffShopScope staffScope;

    public record Result(
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate startDate,
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate endDate,
            List<PayrollRow> daily, List<PayrollRow> monthly, long unknownUnitQuantity, long legacyQuantity) {}
    private record Day(LocalDate date, Long maker) {}
    private record Month(YearMonth month, Long maker) {}

    public Result report(ReportQueryVO query) {
        if (query.getProductId() != null || query.getCategoryId() != null
                || query.getTableId() != null || query.getServerId() != null) {
            throw new ServiceException(400, "薪酬试算仅支持门店和营业日筛选");
        }
        Long shop = staffScope.resolve(query.getShopId());
        var rule = businessDays.getRule(shop);
        var range = DineSalesReportService.range(query, rule);
        // 必须从月初计算，避免只查月末几天时重新获得一次封顶额度。
        var events = mapper.output(shop, range[0].withDayOfMonth(1), range[1]);
        var cups = new HashMap<Day, Integer>();
        long unknown = 0;
        for (var event : events) {
            if (event.getUnitName() == null || event.getUnitName().isBlank()) {
                if (!event.getBusinessDate().isBefore(range[0])) unknown += event.getQuantity();
            } else if ("杯".equals(event.getUnitName())) {
                cups.merge(new Day(event.getBusinessDate(), event.getMakerId()), event.getQuantity(), Integer::sum);
            }
        }
        var ordered = cups.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<Day, Integer> entry) -> entry.getKey().date())
                        .thenComparing(entry -> entry.getKey().maker())).toList();
        var daily = new ArrayList<PayrollRow>();
        var totals = new HashMap<Month, BigDecimal>();
        for (var entry : ordered) {
            var key = entry.getKey();
            int count = entry.getValue();
            if (count <= 0) continue;
            var limitKey = new Month(YearMonth.from(key.date()), key.maker());
            var prior = totals.getOrDefault(limitKey, BigDecimal.ZERO);
            var row = calculate(key.date(), key.maker(), count, prior);
            totals.put(limitKey, prior.add(row.getTotalAmount()));
            if (!key.date().isBefore(range[0])) daily.add(row);
        }
        long legacy = mapper.legacyQuantity(shop, rule.startsAt(range[0]), rule.startsAt(range[1].plusDays(1)));
        return new Result(range[0], range[1], daily, monthlyRows(daily), unknown, legacy);
    }

    private List<PayrollRow> monthlyRows(List<PayrollRow> daily) {
        var groups = daily.stream().collect(Collectors.groupingBy(
                row -> new Month(YearMonth.parse(row.getMonth()), row.getMakerId())));
        return groups.entrySet().stream().map(entry -> {
            var row = new PayrollRow();
            row.setMonth(entry.getKey().month().toString());
            row.setMakerId(entry.getKey().maker());
            row.setWorkDays(entry.getValue().size());
            row.setCupCount(entry.getValue().stream().mapToInt(PayrollRow::getCupCount).sum());
            row.setBaseAmount(entry.getValue().stream().map(PayrollRow::getBaseAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            row.setTierAmount(entry.getValue().stream().map(PayrollRow::getTierAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            row.setTotalAmount(row.getBaseAmount().add(row.getTierAmount()));
            return row;
        }).sorted(Comparator.comparing(PayrollRow::getMonth).thenComparing(PayrollRow::getMakerId)).toList();
    }

    static PayrollRow calculate(LocalDate date, Long maker, int count, BigDecimal paidBefore) {
        var bonus = BigDecimal.valueOf(count >= 50 ? 300 : count >= 30 ? 200 : count >= 15 ? 100 : 0);
        var remaining = BigDecimal.valueOf(5000).subtract(paidBefore).max(BigDecimal.ZERO);
        var total = BigDecimal.valueOf(200).add(bonus).min(remaining);
        var row = new PayrollRow();
        row.setMonth(YearMonth.from(date).toString());
        row.setStatDate(date);
        row.setMakerId(maker);
        row.setCupCount(count);
        row.setWorkDays(1);
        row.setBaseAmount(BigDecimal.valueOf(200).min(total));
        row.setTierAmount(total.subtract(row.getBaseAmount()));
        row.setTotalAmount(total);
        return row;
    }
}
