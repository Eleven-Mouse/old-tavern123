package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.module.order.controller.admin.workpayroll.WorkPayrollRow;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.WorkAttendanceDO;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;

/** 以实际秒数分配跨营业日工时，金额在员工营业日汇总后四舍五入。 */
public final class WorkPayrollCalculator {
    private WorkPayrollCalculator() {}
    private record Key(LocalDate date, Long employee) {}
    private static final BusinessDayRule RULE = new BusinessDayRule("06:00");

    public static List<WorkPayrollRow> daily(List<WorkAttendanceDO> attendance, List<DineProductionEventDO> events,
            LocalDate start, LocalDate end, LocalDateTime effectiveFrom) {
        Map<Key, WorkPayrollRow> rows = new HashMap<>();
        for (var record : attendance) {
            if (record.getStartTime().isBefore(effectiveFrom)) continue;
            LocalDate day = RULE.dateOf(record.getStartTime());
            while (RULE.startsAt(day).isBefore(record.getEndTime()) && !day.isAfter(end)) {
                if (!day.isBefore(start)) {
                    var from = later(record.getStartTime(), RULE.startsAt(day));
                    var to = earlier(record.getEndTime(), RULE.startsAt(day.plusDays(1)));
                    long seconds = Duration.between(from, to).getSeconds();
                    if (seconds > 0) {
                        var row = rows.computeIfAbsent(new Key(day, record.getEmployeeId()), WorkPayrollCalculator::empty);
                        if (Integer.valueOf(1).equals(record.getStatus())) {
                            row.setWorkedSeconds(row.getWorkedSeconds() + seconds);
                            row.setKnownBaseAmount(row.getKnownBaseAmount().add(record.getHourlyRate().multiply(BigDecimal.valueOf(seconds))));
                        } else row.setPendingRecords(row.getPendingRecords() + 1);
                    }
                }
                day = day.plusDays(1);
            }
        }
        for (var event : events) {
            if (event.getCompletedTime().isBefore(effectiveFrom) || !"06:00".equals(event.getDayStart())) continue;
            LocalDate day = event.getBusinessDate();
            if (day.isBefore(start) || day.isAfter(end)) continue;
            var row = rows.computeIfAbsent(new Key(day, event.getMakerId()), WorkPayrollCalculator::empty);
            row.setCupCount(Math.addExact(row.getCupCount(), event.getQuantity()));
        }
        for (var row : rows.values()) {
            row.setWorkedHours(BigDecimal.valueOf(row.getWorkedSeconds()).divide(BigDecimal.valueOf(3600), 4, RoundingMode.HALF_UP));
            row.setKnownBaseAmount(row.getKnownBaseAmount().divide(BigDecimal.valueOf(3600), 2, RoundingMode.HALF_UP));
            boolean missing = row.getPendingRecords() > 0 || row.getCupCount() > 0 && row.getWorkedSeconds() == 0;
            row.setMissingAttendanceDays(missing ? 1 : 0);
            row.setWorkDays(row.getWorkedSeconds() > 0 ? 1 : 0);
            row.setBaseAmount(missing ? null : row.getKnownBaseAmount());
            row.setTierAmount(bonus(row.getCupCount()));
            row.setTotalAmount(missing ? null : row.getBaseAmount().add(row.getTierAmount()));
        }
        return rows.values().stream().sorted(Comparator.comparing(WorkPayrollRow::getStatDate)
                .thenComparing(WorkPayrollRow::getMakerId)).toList();
    }

    public static BigDecimal bonus(int cups) {
        return BigDecimal.valueOf(cups >= 100 ? 300 : cups >= 60 ? 200 : cups >= 30 ? 100 : 0);
    }

    public static List<WorkPayrollRow> monthly(List<WorkPayrollRow> daily) {
        Map<String, WorkPayrollRow> groups = new TreeMap<>();
        for (var source : daily) {
            String key = source.getMonth() + ":" + source.getMakerId();
            var target = groups.computeIfAbsent(key, ignored -> {
                var row = empty(new Key(source.getStatDate(), source.getMakerId())); row.setStatDate(null); return row;
            });
            target.setWorkedSeconds(target.getWorkedSeconds() + source.getWorkedSeconds());
            target.setWorkDays(target.getWorkDays() + source.getWorkDays());
            target.setCupCount(Math.addExact(target.getCupCount(), source.getCupCount()));
            target.setKnownBaseAmount(target.getKnownBaseAmount().add(source.getKnownBaseAmount()));
            target.setTierAmount(target.getTierAmount().add(source.getTierAmount()));
            target.setPendingRecords(target.getPendingRecords() + source.getPendingRecords());
            target.setMissingAttendanceDays(target.getMissingAttendanceDays() + source.getMissingAttendanceDays());
        }
        for (var row : groups.values()) {
            row.setWorkedHours(BigDecimal.valueOf(row.getWorkedSeconds()).divide(BigDecimal.valueOf(3600), 4, RoundingMode.HALF_UP));
            row.setBaseAmount(row.getMissingAttendanceDays() > 0 ? null : row.getKnownBaseAmount());
            row.setTotalAmount(row.getBaseAmount() == null ? null : row.getBaseAmount().add(row.getTierAmount()));
        }
        return new ArrayList<>(groups.values());
    }

    private static WorkPayrollRow empty(Key key) {
        var row = new WorkPayrollRow(); row.setStatDate(key.date()); row.setMonth(YearMonth.from(key.date()).toString());
        row.setMakerId(key.employee()); row.setWorkDays(0); row.setCupCount(0); row.setPendingRecords(0);
        row.setMissingAttendanceDays(0); row.setKnownBaseAmount(BigDecimal.ZERO); row.setTierAmount(BigDecimal.ZERO);
        return row;
    }
    private static LocalDateTime later(LocalDateTime a, LocalDateTime b) { return a.isAfter(b) ? a : b; }
    private static LocalDateTime earlier(LocalDateTime a, LocalDateTime b) { return a.isBefore(b) ? a : b; }
}
