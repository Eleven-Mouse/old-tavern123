package co.yixiang.yshop.module.order.controller.admin.workpayroll;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.*;
import co.yixiang.yshop.module.order.service.workpayroll.*;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/order/work-payroll")
@RequiredArgsConstructor
@Validated
public class WorkPayrollController {
    private final WorkAttendanceService attendance;
    private final WorkPayrollReportService reports;

    @GetMapping("/policy") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:report:query')")
    public CommonResult<WorkPayrollPolicyDO> policy(@RequestParam @Positive Long shopId) { return success(attendance.policy(shopId)); }

    @PostMapping("/activate") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
    public CommonResult<WorkPayrollPolicyDO> activate(@RequestParam @Positive Long shopId) { return success(attendance.activate(shopId)); }

    @GetMapping("/rates") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
    public CommonResult<List<WorkHourlyRateDO>> rates(@RequestParam @Positive Long shopId) { return success(attendance.rates(shopId)); }

    @PostMapping("/rates") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
    public CommonResult<Boolean> rate(@Valid @RequestBody WorkPayrollVO.RateRequest req) { attendance.addRate(req); return success(true); }

    @GetMapping("/attendance") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
    public CommonResult<List<WorkAttendanceDO>> list(@Valid ReportQueryVO query) { return success(attendance.list(query)); }

    @PostMapping("/attendance") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
    public CommonResult<WorkAttendanceDO> save(@Valid @RequestBody WorkPayrollVO.AttendanceRequest req) { return success(attendance.save(req)); }

    @PostMapping("/attendance/{id}/confirm") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
    public CommonResult<Boolean> confirm(@PathVariable @Positive Long id, @Valid @RequestBody WorkPayrollVO.ConfirmRequest req) {
        attendance.confirm(id, req); return success(true);
    }

    @GetMapping("/attendance/{id}/history") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
    public CommonResult<List<WorkAttendanceAuditDO>> history(@PathVariable @Positive Long id, @RequestParam @Positive Long shopId) {
        return success(attendance.history(id, shopId));
    }

    @GetMapping("/report") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:report:query')")
    public CommonResult<WorkPayrollReportService.Result> report(@Valid ReportQueryVO query) { return success(reports.report(query)); }

    @GetMapping("/export") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:report:export')")
    public void export(@Valid ReportQueryVO query, @RequestParam(defaultValue = "daily") @Pattern(regexp = "daily|monthly") String view,
            HttpServletResponse response) throws IOException {
        var report = reports.report(query);
        if (!report.enabled()) throw new co.yixiang.yshop.framework.common.exception.ServiceException(400, "新版工资尚未启用");
        ExcelUtils.write(response, "工时工资试算.xlsx", "非发薪凭证", WorkPayrollRow.class,
                "daily".equals(view) ? report.daily() : report.monthly());
    }
}
