package co.yixiang.yshop.module.order.controller.admin.attribution;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.module.order.service.attribution.AttributionReportService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/order/customer-attribution")
@RequiredArgsConstructor
@Validated
public class CustomerAttributionReportController {
    private final AttributionReportService reports;
    @GetMapping("/report") @PreAuthorize("isAuthenticated() and @ss.hasPermission('customer:attribution:query')")
    public CommonResult<AttributionReportService.Result> report(@Valid AttributionQueryVO query) { return success(reports.report(query)); }
    @GetMapping("/export") @PreAuthorize("isAuthenticated() and @ss.hasPermission('customer:attribution:export')")
    public void export(@Valid AttributionQueryVO query, @RequestParam(defaultValue = "summary") @Pattern(regexp = "summary|detail") String view,
            HttpServletResponse response) throws IOException {
        var report = reports.report(query);
        if ("detail".equals(view)) ExcelUtils.write(response,"个人归属消费明细.xlsx","有效消费",AttributionSaleVO.class,report.lines());
        else ExcelUtils.write(response,"个人归属与复购.xlsx","汇总",AttributionSummaryVO.class,report.employees());
    }
}
