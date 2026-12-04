package co.yixiang.yshop.module.order.controller.admin.workpayroll;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.*;
import co.yixiang.yshop.module.order.service.workpayroll.PayrollStatementService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/order/payroll-statements")
@RequiredArgsConstructor
@Validated
public class PayrollStatementController {
    private final PayrollStatementService service;
    @GetMapping("/workspace") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:report:query')")
    public CommonResult<List<PayrollStatementService.WorkspaceRow>> workspace(@RequestParam(required=false) @Pattern(regexp="\\d{4}-(0[1-9]|1[0-2])") String month) { return success(service.workspace(month)); }
    @GetMapping("/policy") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
    public CommonResult<PayrollStatementService.Configuration> policy() { return success(service.configuration()); }
    @GetMapping @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:report:query')")
    public CommonResult<List<PayrollStatementDO>> list(@RequestParam(required=false) @Positive Long employeeId) { return success(service.list(employeeId)); }
    @GetMapping("/{id}") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:report:query')")
    public CommonResult<PayrollStatementService.Detail> detail(@PathVariable @Positive Long id) { return success(service.detail(id,false)); }
    @GetMapping("/profiles") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
    public CommonResult<List<PayrollProfileDO>> profiles() { return success(service.profiles()); }
    @PostMapping("/profiles") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
    public CommonResult<Boolean> profile(@RequestBody @Valid PayrollStatementVO.Profile req) { service.addProfile(req); return success(true); }
    @PostMapping @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:statement:manage')")
    public CommonResult<PayrollStatementDO> generate(@RequestBody @Valid PayrollStatementVO.Generate req) { return success(service.generate(req)); }
    @PostMapping("/{id}/submit") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:statement:manage')")
    public CommonResult<Boolean> submit(@PathVariable @Positive Long id,@RequestBody @Valid PayrollStatementVO.Action req) { service.transition(id,req,"SUBMIT"); return success(true); }
    @PostMapping("/{id}/return") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:statement:manage')")
    public CommonResult<Boolean> back(@PathVariable @Positive Long id,@RequestBody @Valid PayrollStatementVO.Action req) { service.transition(id,req,"RETURN"); return success(true); }
    @PostMapping("/{id}/approve") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:statement:approve')")
    public CommonResult<Boolean> approve(@PathVariable @Positive Long id,@RequestBody @Valid PayrollStatementVO.Action req) { service.transition(id,req,"APPROVE"); return success(true); }
    @PostMapping("/{id}/issues/{issueId}/resolve") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:statement:approve')")
    public CommonResult<Boolean> resolve(@PathVariable @Positive Long id,@PathVariable @Positive Long issueId,@RequestBody @Valid PayrollStatementVO.Action req) { service.resolve(id,issueId,req); return success(true); }
    @PostMapping("/{id}/payments") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:payment:manage')")
    public CommonResult<Boolean> pay(@PathVariable @Positive Long id,@RequestBody @Valid PayrollStatementVO.Payment req) { service.pay(id,req); return success(true); }
    @PostMapping("/{id}/payments/resolve-request") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:payment:manage')")
    public CommonResult<String> resolveRequest(@PathVariable @Positive Long id,@RequestBody @Valid PayrollStatementVO.Reverse req) { return success(service.resolvePaymentRequest(id,req)); }
    @PostMapping("/{id}/payments/{paymentId}/reverse") @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:payment:manage')")
    public CommonResult<Boolean> reverse(@PathVariable @Positive Long id,@PathVariable @Positive Long paymentId,@RequestBody @Valid PayrollStatementVO.Reverse req) { service.reverse(id,paymentId,req); return success(true); }
}
