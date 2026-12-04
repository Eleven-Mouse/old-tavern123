package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.admin.attribution.AttributionQueryVO;
import co.yixiang.yshop.module.order.dal.mysql.attribution.MemberPerformanceQueryMapper;
import co.yixiang.yshop.module.order.service.attribution.MemberPerformanceReportService;
import co.yixiang.yshop.module.order.service.workpayroll.PayrollStatementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/staff/payroll/me/member-performance")
@RequiredArgsConstructor
@Validated
@PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:self:query')")
public class StaffMemberPerformanceController {
    private final MemberPerformanceReportService reports;
    private final PayrollStatementService payroll;
    @GetMapping
    public CommonResult<List<MemberPerformanceQueryMapper.Row>> report(@Valid AttributionQueryVO query) {
        query.setEmployeeId(payroll.employee());
        return success(reports.report(query));
    }
}
