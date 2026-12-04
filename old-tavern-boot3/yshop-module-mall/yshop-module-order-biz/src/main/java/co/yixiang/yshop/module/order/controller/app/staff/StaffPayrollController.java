package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.admin.attribution.AttributionQueryVO;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.PayrollStatementVO;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.PayrollStatementDO;
import co.yixiang.yshop.module.order.service.attribution.AttributionReportService;
import co.yixiang.yshop.module.order.service.workpayroll.PayrollStatementService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/staff/payroll/me")
@RequiredArgsConstructor
@Validated
@PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:self:query')")
public class StaffPayrollController {
    private final PayrollStatementService service;
    private final AttributionReportService attribution;
    @GetMapping public CommonResult<List<PayrollStatementDO>> list() {
        return success(service.list(service.employee()).stream().filter(s -> !"DRAFT".equals(s.getStatus())).toList());
    }
    @GetMapping("/{id}") public CommonResult<PayrollStatementService.Detail> detail(@PathVariable @Positive Long id) { return success(service.detail(id,true)); }
    @GetMapping("/performance") public CommonResult<AttributionReportService.Result> performance(@Valid AttributionQueryVO query) {
        query.setEmployeeId(service.employee()); return success(attribution.report(query));
    }
    @PostMapping("/{id}/check") public CommonResult<Boolean> check(@PathVariable @Positive Long id,@RequestBody @Valid PayrollStatementVO.Action req) { service.feedback(id,req,false); return success(true); }
    @PostMapping("/{id}/issues") public CommonResult<Boolean> issue(@PathVariable @Positive Long id,@RequestBody @Valid PayrollStatementVO.Action req) { service.feedback(id,req,true); return success(true); }
}
