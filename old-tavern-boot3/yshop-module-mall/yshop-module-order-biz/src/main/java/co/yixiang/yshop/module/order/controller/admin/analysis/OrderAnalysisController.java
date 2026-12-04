package co.yixiang.yshop.module.order.controller.admin.analysis;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.OrderAnalysisQueryReqVO;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.OrderAnalysisExportExcelVO;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.ProductRankQueryReqVO;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.BartenderCupExportExcelVO;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.ServerCommissionExportExcelVO;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.WeeklyProductSalesExportExcelVO;
import co.yixiang.yshop.module.order.service.analysis.OrderAnalysisService;
import co.yixiang.yshop.module.order.service.salary.BartenderSalaryService;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.time.YearMonth;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.RequestParam;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 经营分析")
@RestController
@RequestMapping("/order/analysis")
@Validated
public class OrderAnalysisController {
    @Resource private OrderAnalysisService orderAnalysisService;
    @Resource private BartenderSalaryService bartenderSalaryService;

    @GetMapping("/week-sales") @Operation(summary = "获得周销量统计")
    @PreAuthorize("@ss.hasPermission('order:analysis:query')")
    public CommonResult<List<Map<String, Object>>> weekSales(@Valid OrderAnalysisQueryReqVO query) { return success(orderAnalysisService.weekSales(query)); }

    @GetMapping("/month-sales") @Operation(summary = "获得月销量统计")
    @PreAuthorize("@ss.hasPermission('order:analysis:query')")
    public CommonResult<Map<String, Object>> monthSales(@Valid OrderAnalysisQueryReqVO query) { return success(orderAnalysisService.monthSales(query)); }

    @GetMapping("/products") @Operation(summary = "获得单品分析")
    @PreAuthorize("@ss.hasPermission('order:analysis:query')")
    public CommonResult<List<Map<String, Object>>> products(@Valid OrderAnalysisQueryReqVO query) { return success(orderAnalysisService.productAnalysis(query)); }

    @GetMapping("/product-rank") @Operation(summary = "获得单品畅销/滞销榜")
    @PreAuthorize("@ss.hasPermission('order:analysis:query')")
    public CommonResult<List<Map<String, Object>>> productRank(@Valid ProductRankQueryReqVO query) { return success(orderAnalysisService.productRank(query)); }

    @GetMapping("/tables") @Operation(summary = "获得桌台分析")
    @PreAuthorize("@ss.hasPermission('order:analysis:query')")
    public CommonResult<List<Map<String, Object>>> tables(@Valid OrderAnalysisQueryReqVO query) { return success(orderAnalysisService.tableAnalysis(query)); }

    @GetMapping("/servers") @Operation(summary = "获得服务员统计")
    @PreAuthorize("@ss.hasPermission('order:analysis:query')")
    public CommonResult<List<Map<String, Object>>> servers(@Valid OrderAnalysisQueryReqVO query) { return success(orderAnalysisService.serverAnalysis(query)); }

    @GetMapping("/bartender-salary") @Operation(summary = "获得主调出杯薪酬统计")
    @PreAuthorize("@ss.hasPermission('order:analysis:query')")
    public CommonResult<List<Map<String, Object>>> bartenderSalary(@RequestParam(value = "month", required = false) String month) {
        YearMonth target = month == null || month.isBlank() ? YearMonth.now() : YearMonth.parse(month);
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        return success(bartenderSalaryService.getMonth(target, shopId));
    }

    @GetMapping("/bartender-cups") @Operation(summary = "获得主调每日出杯统计")
    @PreAuthorize("@ss.hasPermission('salary:report:query')")
    public CommonResult<List<Map<String, Object>>> bartenderCups(@RequestParam(value = "startDate", required = false) LocalDate startDate,
                                                                  @RequestParam(value = "endDate", required = false) LocalDate endDate) {
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        LocalDate start = startDate == null ? end.withDayOfMonth(1) : startDate;
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        return success(bartenderSalaryService.getDaily(start, end, shopId));
    }

    @GetMapping("/production-cups")
    @PreAuthorize("@ss.hasPermission('order:production-cups:query')")
    public CommonResult<List<Map<String, Object>>> productionCups(@RequestParam(required = false) LocalDate startDate,
                                                                  @RequestParam(required = false) LocalDate endDate) {
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        LocalDate start = startDate == null ? end.withDayOfMonth(1) : startDate;
        if (start.isAfter(end) || java.time.temporal.ChronoUnit.DAYS.between(start, end) > 366) {
            throw new co.yixiang.yshop.framework.common.exception.ServiceException(400, "请选择一年以内的有效日期范围");
        }
        return success(bartenderSalaryService.getDaily(start, end, SecurityFrameworkUtils.getLoginUser().getShopId())
                .stream().map(row -> Map.<String, Object>of("statDate", row.get("statDate"), "makerId", row.get("makerId"), "cupCount", row.get("cupCount"))).toList());
    }

    @GetMapping("/export-bartender-cups") @Operation(summary = "导出主调出杯统计表")
    @PreAuthorize("@ss.hasPermission('salary:report:export')")
    public void exportBartenderCups(@RequestParam(value = "startDate", required = false) LocalDate startDate,
                                    @RequestParam(value = "endDate", required = false) LocalDate endDate,
                                    HttpServletResponse response) throws IOException {
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        LocalDate start = startDate == null ? end.withDayOfMonth(1) : startDate;
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        List<BartenderCupExportExcelVO> rows = bartenderSalaryService.getDaily(start, end, shopId).stream().map(row -> {
            BartenderCupExportExcelVO excel = new BartenderCupExportExcelVO();
            excel.setStatDate((LocalDate) row.get("statDate")); excel.setMakerId((Long) row.get("makerId"));
            excel.setCupCount((Integer) row.get("cupCount")); excel.setBaseAmount((java.math.BigDecimal) row.get("baseAmount"));
            excel.setTierAmount((java.math.BigDecimal) row.get("tierAmount")); excel.setTotalAmount((java.math.BigDecimal) row.get("totalAmount"));
            return excel;
        }).toList();
        ExcelUtils.write(response, "主调出杯统计表.xls", "主调出杯", BartenderCupExportExcelVO.class, rows);
    }

    @GetMapping("/export-server-commission") @Operation(summary = "导出服务员提成统计表")
    @PreAuthorize("@ss.hasPermission('salary:report:export')")
    public void exportServerCommission(@Valid OrderAnalysisQueryReqVO query, HttpServletResponse response) throws IOException {
        List<ServerCommissionExportExcelVO> rows = orderAnalysisService.serverAnalysis(query).stream().map(row -> {
            ServerCommissionExportExcelVO excel = new ServerCommissionExportExcelVO();
            excel.setServerId((Long) row.get("serverId")); excel.setOrderCount((Integer) row.get("orderCount"));
            excel.setGuidedOrderAmount((java.math.BigDecimal) row.get("guidedOrderAmount")); excel.setMemberBindingCount((Long) row.get("memberBindingCount"));
            return excel;
        }).toList();
        ExcelUtils.write(response, "服务员提成统计表.xls", "服务员提成", ServerCommissionExportExcelVO.class, rows);
    }

    @GetMapping("/export-weekly-product-sales") @Operation(summary = "导出每周单品销量表")
    @PreAuthorize("@ss.hasPermission('salary:report:export')")
    public void exportWeeklyProductSales(@Valid OrderAnalysisQueryReqVO query, HttpServletResponse response) throws IOException {
        List<WeeklyProductSalesExportExcelVO> rows = orderAnalysisService.weekSales(query).stream().map(row -> {
            WeeklyProductSalesExportExcelVO excel = new WeeklyProductSalesExportExcelVO();
            excel.setProductName((String) row.get("productName")); excel.setQuantity((Integer) row.get("quantity"));
            excel.setLastWeekQuantity((Integer) row.get("lastWeekQuantity")); excel.setWeekOnWeek((java.math.BigDecimal) row.get("weekOnWeek"));
            return excel;
        }).toList();
        ExcelUtils.write(response, "每周单品销量表.xls", "周销量", WeeklyProductSalesExportExcelVO.class, rows);
    }

    @GetMapping("/export-excel") @Operation(summary = "导出经营分析 Excel")
    @PreAuthorize("@ss.hasPermission('order:analysis:export')")
    public void export(@Valid OrderAnalysisQueryReqVO query, HttpServletResponse response) throws IOException {
        List<OrderAnalysisExportExcelVO> rows = orderAnalysisService.exportRows(query);
        ExcelUtils.write(response, "经营数据.xls", "数据", OrderAnalysisExportExcelVO.class, rows);
    }
}
