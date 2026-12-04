package co.yixiang.yshop.module.order.controller.admin.reporting;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.service.accounting.*;
import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.converters.longconverter.LongStringConverter;
import com.alibaba.excel.write.style.column.LongestMatchColumnWidthStyleStrategy;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.*;

@RestController
@RequestMapping("/order/sales-analysis")
@Validated
@RequiredArgsConstructor
public class SalesAnalysisController {
    private final SalesAnalysisService service;

    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:analysis:query')")
    public CommonResult<SalesAnalysisService.Result> report(@Valid SalesAnalysisQueryVO query) {
        return CommonResult.success(service.report(query));
    }

    @GetMapping("/export")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:analysis:export')")
    public void export(@Valid SalesAnalysisQueryVO query, HttpServletResponse response) throws IOException {
        var result = service.export(query);
        var metadata = List.<List<?>>of(
                List.of("店铺", "旧约酒馆"), List.of("视图", viewName(query.getView())),
                List.of("营业日区间", result.startDate() + " 至 " + result.endDate()),
                List.of("时区与分界", "Asia/Shanghai " + result.dayStart()),
                List.of("日期口径", "按下单营业日统计已结账且未退款的堂食订单，不是收款日到账报表"),
                List.of("筛选", "品类=" + label(result.options().categories(), query.getCategoryId()) + "; 商品=" + label(result.options().products(), query.getProductId()) + "; 桌台=" + label(result.options().tables(), query.getTableId()) + "; 服务员=" + label(result.options().servers(), query.getServerId())),
                List.of("金额口径", "整单实收按原价占比分摊后筛选；分组未知值标注未知，明细空值也表示未知而非零；毛利不含人工租金等费用"),
                List.of("单位口径", "份数为混合单位数量；杯数仅计单位快照为杯的商品，不等于实际出品数"),
                List.of("服务员口径", "服务员按订单归属；绑定数按实际操作人，不等于永久归属、复购或提成"),
                List.of("数据质量", "成本缺失=" + result.summary().missingCostLines() + "; 无法分摊=" + result.summary().unallocatedLines() + "; 品类缺失排除=" + result.excludedUnknownCategoryLines()),
                List.of("前移7天对比", result.previousStartDate() == null ? "本视图不启用" : result.previousStartDate() + " 至 " + result.previousEndDate() + "，份数=" + result.previousQuantity()),
                List.of("导出范围", "全部符合条件记录，共" + result.total() + "行，不受页面分页限制"));
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment;filename=sales-analysis.xlsx");
        try (var writer = EasyExcel.write(response.getOutputStream()).autoCloseStream(false)
                .registerConverter(new LongStringConverter())
                .registerWriteHandler(new LongestMatchColumnWidthStyleStrategy()).build()) {
            writer.write(metadata, EasyExcel.writerSheet(0, "统计口径").build());
            if ("detail".equals(query.getView())) {
                writer.write(result.rows(), EasyExcel.writerSheet(1, "全部经营明细").head(SalesLine.class).build());
            } else {
                var head = List.of("对象", "匹配订单数", "份数（混合单位）", "分摊实收", "原料成本", "参考销售毛利", "计杯商品数量", "订单均额", "绑定操作次数", "商品单位数量（快照）").stream().map(List::of).toList();
                var rows = result.rows().stream().map(row -> {
                    var group = row instanceof DineSalesReportService.Group g ? g : null;
                    var bucket = row instanceof SalesAnalysisService.Bucket b ? b : null;
                    var summary = group == null ? Objects.requireNonNull(bucket).summary() : group.summary();
                    return Arrays.asList(group == null ? bucket.name() : group.name(), summary.orderCount(), summary.quantity(),
                            known(summary.salesAmount()), known(summary.costAmount()), known(summary.grossProfit()), summary.cupCount(),
                            group == null ? "不适用" : known(group.averageAmount()), group == null ? "不适用" : group.bindingEventCount(),
                            group != null && List.of("week", "product").contains(query.getView()) ? result.productUnits().getOrDefault(group.id().toString(), Map.of()).entrySet().stream().map(entry -> entry.getValue() + entry.getKey()).collect(java.util.stream.Collectors.joining(" / ")) : "不适用");
                }).toList();
                writer.write(rows, EasyExcel.writerSheet(1, "全部统计记录").head(head).build());
            }
        }
    }

    private static Object known(Object value) { return value == null ? "未知" : value; }

    private static String label(List<SalesAnalysisService.Option> options, Object id) {
        if (id == null) return "全部";
        return options.stream().filter(option -> option.id().equals(id.toString())).map(SalesAnalysisService.Option::name).findFirst().orElse("历史记录 #" + id);
    }

    private static String viewName(String view) {
        return switch (view) {
            case "week" -> "周销量对比"; case "month" -> "月度汇总"; case "product" -> "商品排行";
            case "table" -> "桌台分析"; case "server" -> "服务员分析"; default -> "经营明细";
        };
    }
}
