package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.WorkAttendanceDO;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class WorkPayrollCalculatorTest {
    private final LocalDate day = LocalDate.of(2026, 10, 21);
    private final LocalDateTime effective = day.atTime(6, 0);

    @Test void zeroCupsStillPaysActualConfirmedHours() {
        var rows = WorkPayrollCalculator.daily(List.of(shift(day.atTime(18, 0), day.plusDays(1).atTime(2, 0), "25", 1)), List.of(), day, day, effective);
        assertEquals(1, rows.size()); money("200", rows.get(0).getBaseAmount()); money("200", rows.get(0).getTotalAmount());
        money("8", rows.get(0).getWorkedHours()); assertEquals(0, rows.get(0).getCupCount());
    }
    @Test void highestTierOnlyAtNewThresholds() {
        int[] cups = {0, 15, 29, 30, 59, 60, 99, 100, 1000};
        int[] expected = {0, 0, 0, 100, 100, 200, 200, 300, 300};
        for (int i = 0; i < cups.length; i++) money("" + expected[i], WorkPayrollCalculator.bonus(cups[i]));
    }
    @Test void crossSixAmSplitsHoursWithoutDuplication() {
        var rows = WorkPayrollCalculator.daily(List.of(shift(day.plusDays(1).atTime(5, 0), day.plusDays(1).atTime(7, 0), "25", 1)), List.of(), day, day.plusDays(1), effective);
        assertEquals(2, rows.size()); for (var row : rows) money("25", row.getBaseAmount());
        assertEquals(7200, rows.stream().mapToLong(r -> r.getWorkedSeconds()).sum());
    }
    @Test void multipleShiftsSumBaseButBonusOnlyOnce() {
        var a = shift(day.atTime(18, 0), day.atTime(20, 0), "25", 1);
        var b = shift(day.atTime(21, 0), day.atTime(23, 0), "30", 1);
        var row = WorkPayrollCalculator.daily(List.of(a, b), List.of(event(30)), day, day, effective).get(0);
        money("110", row.getBaseAmount()); money("100", row.getTierAmount()); money("210", row.getTotalAmount());
    }
    @Test void pendingHoursAndOutputWithoutHoursAreUnknownNotZero() {
        var row = WorkPayrollCalculator.daily(List.of(shift(day.atTime(18, 0), day.atTime(22, 0), "25", 0)), List.of(event(60)), day, day, effective).get(0);
        assertNull(row.getBaseAmount()); assertNull(row.getTotalAmount()); money("200", row.getTierAmount()); assertEquals(1, row.getPendingRecords());
        row = WorkPayrollCalculator.daily(List.of(), List.of(event(100)), day, day, effective).get(0);
        assertNull(row.getTotalAmount()); assertEquals(1, row.getMissingAttendanceDays());
    }
    @Test void monthHasNoCapAndSubRangeDoesNotConsumeCap() {
        var shifts = new ArrayList<WorkAttendanceDO>();
        for (int i = 0; i < 25; i++) shifts.add(shift(day.withDayOfMonth(1).plusDays(i).atTime(18, 0), day.withDayOfMonth(1).plusDays(i+1).atTime(2, 0), "40", 1));
        var rows = WorkPayrollCalculator.daily(shifts, List.of(), day.withDayOfMonth(1), day.withDayOfMonth(31), day.withDayOfMonth(1).atTime(6, 0));
        money("8000", WorkPayrollCalculator.monthly(rows).get(0).getTotalAmount());
        money("320", WorkPayrollCalculator.daily(shifts, List.of(), day, day, day.withDayOfMonth(1).atTime(6, 0)).get(0).getTotalAmount());
    }
    @Test void preActivationFactsAndOldBoundaryAreNotReclassified() {
        var event = event(100); event.setCompletedTime(effective.minusSeconds(1));
        assertTrue(WorkPayrollCalculator.daily(List.of(), List.of(event), day, day, effective).isEmpty());
        event.setCompletedTime(day.atTime(22, 0)); event.setDayStart("04:00");
        assertTrue(WorkPayrollCalculator.daily(List.of(), List.of(event), day, day, effective).isEmpty());
    }
    @Test void completedQuantitiesCountRegardlessOfUnit() {
        var missing = event(20); missing.setUnitName(null);
        var bottle = event(10); bottle.setUnitName("瓶");
        var row = WorkPayrollCalculator.daily(List.of(), List.of(missing, bottle), day, day, effective).get(0);
        assertEquals(30, row.getCupCount()); money("100", row.getTierAmount());
    }
    @Test void partialHoursUseSecondsAndRoundOnlyDayTotal() {
        var shift = shift(day.atTime(18, 0), day.atTime(18, 30, 30), "25", 1);
        var row = WorkPayrollCalculator.daily(List.of(shift), List.of(), day, day, effective).get(0);
        money("12.71", row.getBaseAmount());
    }
    private WorkAttendanceDO shift(LocalDateTime from, LocalDateTime to, String rate, int status) {
        var row = new WorkAttendanceDO(); row.setEmployeeId(3L); row.setStartTime(from); row.setEndTime(to); row.setHourlyRate(new BigDecimal(rate)); row.setStatus(status); return row;
    }
    private DineProductionEventDO event(int n) {
        var row = new DineProductionEventDO(); row.setMakerId(3L); row.setQuantity(n); row.setUnitName("杯"); row.setBusinessDate(day); row.setCompletedTime(day.atTime(22, 0)); row.setDayStart("06:00"); return row;
    }
    private void money(String n, BigDecimal actual) { assertNotNull(actual); assertEquals(0, new BigDecimal(n).compareTo(actual)); }
}
