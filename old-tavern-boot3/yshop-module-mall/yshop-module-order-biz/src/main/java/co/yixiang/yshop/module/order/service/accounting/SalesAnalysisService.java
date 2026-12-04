package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.module.order.controller.admin.reporting.*;
import co.yixiang.yshop.module.store.api.setting.*;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SalesAnalysisService {
    private final DineSalesReportService sales;
    private final StoreBusinessDayApi businessDays;
    private final AdminUserApi users;
    private final StaffShopScope staffScope;

    public record Bucket(String name, DineSalesReportService.Summary summary) {}
    public record Option(String id, String name) {}
    public record Options(List<Option> products, List<Option> categories, List<Option> tables, List<Option> servers) {}
    public record Result(String startDate, String endDate, String dayStart,
                         String previousStartDate, String previousEndDate,
                         DineSalesReportService.Summary summary, int previousQuantity,
                         long excludedUnknownCategoryLines, List<Bucket> trend, List<Bucket> months, List<Bucket> categories,
                         List<Bucket> hours, Map<String, Integer> units, Map<String, Map<String, Integer>> productUnits,
                         List<DineSalesReportService.Group> ranking, Options options,
                         List<?> rows, long total) {}

    public ReportQueryVO query(SalesAnalysisQueryVO request) {
        Long shop = staffScope.resolve(request.getShopId());
        LocalDate today = businessDays.getRule(shop).dateOf(LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
        LocalDate[] range = dates(request.getPreset(), today, request.getStartDate(), request.getEndDate());
        var query = new ReportQueryVO();
        query.setShopId(shop); query.setStartDate(range[0]); query.setEndDate(range[1]);
        query.setPeriod("week".equals(request.getView()) ? "week" : "range");
        query.setCategoryId(request.getCategoryId()); query.setProductId(request.getProductId());
        query.setTableId(request.getTableId()); query.setServerId(request.getServerId());
        return query;
    }

    static LocalDate[] dates(String preset, LocalDate today, LocalDate start, LocalDate end) {
        return switch (preset) {
            case "today" -> new LocalDate[]{today, today};
            case "yesterday" -> new LocalDate[]{today.minusDays(1), today.minusDays(1)};
            case "lastWeek" -> new LocalDate[]{today.with(DayOfWeek.MONDAY).minusWeeks(1), today.with(DayOfWeek.MONDAY).minusDays(1)};
            case "thisMonth" -> new LocalDate[]{today.withDayOfMonth(1), today};
            case "lastMonth" -> new LocalDate[]{today.withDayOfMonth(1).minusMonths(1), today.withDayOfMonth(1).minusDays(1)};
            case "custom" -> new LocalDate[]{Objects.requireNonNull(start), Objects.requireNonNull(end)};
            default -> new LocalDate[]{today.with(DayOfWeek.MONDAY), today};
        };
    }

    public Result report(SalesAnalysisQueryVO request) {
        return build(request, false);
    }

    public Result export(SalesAnalysisQueryVO request) {
        return build(request, true);
    }

    private Result build(SalesAnalysisQueryVO request, boolean allRows) {
        var query = query(request);
        var report = sales.report(query);
        // 选项来自同区间的未筛选报表，避免选中一项后其他选项消失。
        var baseQuery = new ReportQueryVO();
        baseQuery.setShopId(query.getShopId()); baseQuery.setStartDate(query.getStartDate()); baseQuery.setEndDate(query.getEndDate());
        boolean filtered = query.getProductId() != null || query.getCategoryId() != null || query.getTableId() != null || query.getServerId() != null;
        var base = filtered ? sales.report(baseQuery) : report;
        var ids = base.servers().stream().map(DineSalesReportService.Group::id).toList();
        var names = ids.isEmpty() ? Map.<Long, String>of() : users.getUserList(ids).stream()
                .filter(user -> user.getNickname() != null).collect(Collectors.toMap(user -> user.getId(), user -> user.getNickname(), (a, b) -> a));
        var servers = report.servers().stream().map(group -> named(group, names)).toList();
        var rule = new BusinessDayRule(report.dayStart());
        var trend = buckets(report.lines(), line -> rule.dateOf(line.getCreateTime()).toString(),
                query.getStartDate().datesUntil(query.getEndDate().plusDays(1)).map(LocalDate::toString).toList());
        var months = buckets(report.lines(), line -> YearMonth.from(rule.dateOf(line.getCreateTime())).toString(),
                java.util.stream.Stream.iterate(YearMonth.from(query.getStartDate()), month -> !month.isAfter(YearMonth.from(query.getEndDate())), month -> month.plusMonths(1)).map(YearMonth::toString).toList());
        int firstHour = LocalTime.parse(report.dayStart()).getHour();
        var hours = buckets(report.lines(), line -> String.format("%02d:00", line.getCreateTime().getHour()),
                java.util.stream.IntStream.range(0, 24).mapToObj(i -> String.format("%02d:00", (i + firstHour) % 24)).toList());
        var units = units(report.lines());
        var productUnits = report.lines().stream().filter(line -> line.getProductId() != null)
                .collect(Collectors.groupingBy(line -> line.getProductId().toString(), Collectors.collectingAndThen(Collectors.toList(), SalesAnalysisService::units)));
        var categories = new TreeSet<String>();
        base.lines().stream().map(SalesLine::getCategoryId).filter(Objects::nonNull).forEach(value -> Arrays.stream(value.split(",")).map(String::trim).filter(id -> id.matches("\\d+")).forEach(categories::add));
        var options = new Options(options(base.products()), categories.stream().map(id -> new Option(id, "历史品类 #" + id)).toList(),
                options(base.tables()), base.servers().stream().map(group -> new Option(group.id().toString(), names.getOrDefault(group.id(), "员工 #" + group.id()))).toList());
        var products = sorted(report.products(), request.getSort());
        List<?> rows = switch (request.getView()) {
            case "detail" -> report.lines();
            case "month" -> months;
            case "table" -> report.tables();
            case "server" -> servers;
            default -> products;
        };
        int from = Math.min(rows.size(), (request.getPageNo() - 1) * request.getPageSize());
        return new Result(report.startDate().toString(), report.endDate().toString(), report.dayStart(),
                "week".equals(request.getView()) ? query.getStartDate().minusWeeks(1).toString() : null,
                "week".equals(request.getView()) ? query.getEndDate().minusWeeks(1).toString() : null,
                report.summary(), report.previousProducts().stream().mapToInt(group -> group.summary().quantity()).sum(),
                report.excludedUnknownCategoryLines(), trend, months,
                buckets(report.lines(), SalesAnalysisService::categoryKey, report.lines().stream().map(SalesAnalysisService::categoryKey).distinct().sorted().toList()), hours, units, productUnits,
                products.stream().limit(10).toList(), options, allRows ? rows : rows.subList(from, Math.min(from + request.getPageSize(), rows.size())), rows.size());
    }

    static List<Bucket> buckets(List<SalesLine> lines, Function<SalesLine, String> key, List<String> keys) {
        var grouped = lines.stream().filter(line -> line.getCreateTime() != null).collect(Collectors.groupingBy(key));
        return keys.stream().map(name -> new Bucket(name, DineSalesReportService.summarize(grouped.getOrDefault(name, List.of())))).toList();
    }

    private static String categoryKey(SalesLine line) {
        if (line.getCategoryId() == null || line.getCategoryId().isBlank()) return "未归类";
        return Arrays.stream(line.getCategoryId().split(",")).map(String::trim).filter(id -> !id.isEmpty()).distinct().sorted().collect(Collectors.joining(","));
    }

    private static Map<String, Integer> units(List<SalesLine> lines) {
        var units = new TreeMap<String, Integer>();
        lines.forEach(line -> units.merge(line.getUnitName() == null || line.getUnitName().isBlank() ? "单位待核对" : line.getUnitName(), line.getQuantity() == null ? 0 : line.getQuantity(), Integer::sum));
        return units;
    }

    static List<DineSalesReportService.Group> sorted(List<DineSalesReportService.Group> groups, String sort) {
        Comparator<DineSalesReportService.Group> order = Comparator.comparingInt(group -> group.summary().quantity());
        if (!"slow".equals(sort)) order = order.reversed();
        return groups.stream().sorted(order.thenComparing(DineSalesReportService.Group::id)).toList();
    }

    private static DineSalesReportService.Group named(DineSalesReportService.Group group, Map<Long, String> names) {
        return new DineSalesReportService.Group(group.id(), names.getOrDefault(group.id(), "员工 #" + group.id()), group.summary(), group.averageAmount(), group.peakHour(), group.customerCount(), group.bindingEventCount());
    }

    private static List<Option> options(List<DineSalesReportService.Group> groups) {
        return groups.stream().map(group -> new Option(group.id().toString(), group.name() == null ? "历史记录 #" + group.id() : group.name())).toList();
    }
}
