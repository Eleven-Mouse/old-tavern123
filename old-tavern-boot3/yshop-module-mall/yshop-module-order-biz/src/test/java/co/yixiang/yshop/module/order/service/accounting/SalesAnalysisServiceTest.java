package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.controller.admin.reporting.*;
import co.yixiang.yshop.module.store.api.setting.*;
import co.yixiang.yshop.module.store.api.storeshop.StoreShopApi;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SalesAnalysisServiceTest {
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void presetsUseBusinessDateAndHandleYearAndMonthBoundaries() {
        var today = LocalDate.of(2026, 1, 1);
        assertArrayEquals(new LocalDate[]{LocalDate.of(2025, 12, 1), LocalDate.of(2025, 12, 31)}, SalesAnalysisService.dates("lastMonth", today, null, null));
        assertArrayEquals(new LocalDate[]{LocalDate.of(2025, 12, 22), LocalDate.of(2025, 12, 28)}, SalesAnalysisService.dates("lastWeek", today, null, null));
        assertArrayEquals(new LocalDate[]{LocalDate.of(2025, 12, 29), today}, SalesAnalysisService.dates("thisWeek", today, null, null));
        var rule = new BusinessDayRule("06:00");
        assertEquals(LocalDate.of(2025, 12, 31), rule.dateOf(today.atTime(5, 59, 59)));
        assertEquals(today, rule.dateOf(today.atTime(6, 0)));
    }

    @Test void monthAndHourAggregationPreservesUnknownCostAndDeduplicatesOrders() {
        var a = line(1, "2026-11-01T05:59:59", "12.50", null);
        var b = line(1, "2026-11-01T05:59:59", "7.50", "2.00");
        var rule = new BusinessDayRule("06:00");
        var buckets = SalesAnalysisService.buckets(List.of(a, b), row -> YearMonth.from(rule.dateOf(row.getCreateTime())).toString(), List.of("2026-10", "2026-11"));
        assertEquals(1, buckets.get(0).summary().orderCount());
        assertEquals(2, buckets.get(0).summary().quantity());
        assertEquals(new BigDecimal("20.00"), buckets.get(0).summary().salesAmount());
        assertNull(buckets.get(0).summary().grossProfit());
        assertEquals(0, buckets.get(1).summary().orderCount());
    }

    @Test void newReportPagesOnServerAndExportIncludesAllRowsWithSameTotals() {
        var user = new LoginUser().setId(7L).setUserType(2).setShopId(42L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        var sales = mock(DineSalesReportService.class);
        var users = mock(AdminUserApi.class);
        var service = new SalesAnalysisService(sales, shop -> new BusinessDayRule("06:00"), users, new StaffShopScope(mock(StoreShopApi.class)));
        var lines = List.of(line(1, "2026-10-31T21:00:00", "12.00", "2.00"), line(2, "2026-11-01T05:30:00", "8.00", "1.00"));
        lines.get(1).setUnitName("瓶");
        var summary = DineSalesReportService.summarize(lines);
        when(sales.report(any())).thenReturn(new DineSalesReportService.Result(LocalDate.of(2026, 10, 31), LocalDate.of(2026, 10, 31), "06:00", lines, summary, List.of(), List.of(), List.of(), List.of(), 0));
        var request = new SalesAnalysisQueryVO(); request.setShopId(42L); request.setPreset("custom"); request.setStartDate(LocalDate.of(2026, 10, 31)); request.setEndDate(request.getStartDate()); request.setView("detail"); request.setPageSize(1); request.setPageNo(2);
        var result = service.report(request);
        assertEquals(2, result.total()); assertEquals(1, result.rows().size()); assertSame(lines.get(1), result.rows().get(0));
        assertEquals(2, result.trend().get(0).summary().orderCount());
        assertEquals(1, result.months().size()); assertEquals("2026-10", result.months().get(0).name());
        assertEquals(Map.of("杯", 1, "瓶", 1), result.productUnits().get("101"));
        assertEquals(1, result.categories().size()); assertEquals(2, result.categories().get(0).summary().quantity());
        assertEquals(2, service.export(request).rows().size());
        assertEquals(result.summary(), service.export(request).summary());
        request.setShopId(99L); assertThrows(RuntimeException.class, () -> service.report(request));
    }

    @Test void paginationAndCustomDateConstraintsRejectInvalidInput() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var query = new SalesAnalysisQueryVO(); query.setPreset("custom"); query.setPageSize(101);
            assertFalse(factory.getValidator().validate(query).isEmpty());
            query.setStartDate(LocalDate.of(2026, 1, 1)); query.setEndDate(LocalDate.of(2027, 1, 2));
            assertFalse(query.isDateRangeValid());
        }
    }

    private SalesLine line(long order, String time, String revenue, String cost) {
        var line = new SalesLine(); line.setOrderId(order); line.setProductId(101L); line.setCreateTime(LocalDateTime.parse(time)); line.setQuantity(1); line.setUnitName("杯"); line.setCategoryId("10,20");
        line.setSalesAmount(new BigDecimal(revenue)); line.setCostAmount(cost == null ? null : new BigDecimal(cost)); line.setGrossProfit(cost == null ? null : line.getSalesAmount().subtract(line.getCostAmount()));
        return line;
    }
}
