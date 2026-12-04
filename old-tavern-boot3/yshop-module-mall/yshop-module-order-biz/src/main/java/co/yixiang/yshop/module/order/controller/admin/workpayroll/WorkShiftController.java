package co.yixiang.yshop.module.order.controller.admin.workpayroll;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.WorkShiftDO;
import co.yixiang.yshop.module.order.service.workpayroll.WorkShiftService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/order/work-shifts")
@RequiredArgsConstructor
@Validated
@PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:attendance:manage')")
public class WorkShiftController {
    public record Start(@NotNull @Positive Long employeeId, @NotBlank @Size(max=64) String requestId) {}
    public record Finish(@NotNull @PositiveOrZero Integer expectedVersion) {}
    private final WorkShiftService service;
    @GetMapping("/active")
    public CommonResult<List<WorkShiftDO>> active() { return success(service.active()); }
    @PostMapping("/start")
    public CommonResult<WorkShiftDO> start(@Valid @RequestBody Start req) { return success(service.start(req.employeeId(),req.requestId())); }
    @PostMapping("/{id}/finish")
    public CommonResult<WorkShiftDO> finish(@PathVariable @Positive Long id,@Valid @RequestBody Finish req) { return success(service.finish(id,req.expectedVersion())); }
}
