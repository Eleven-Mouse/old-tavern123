package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.service.dineorder.StaffPaymentAssistanceService;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/staff/payment-assistance")
@RequiredArgsConstructor
@Validated
public class StaffPaymentAssistanceController {
    private final StaffPaymentAssistanceService service;
    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<List<StaffPaymentAssistanceService.Task>> pending() { return success(service.pending()); }

    @PostMapping("/{id}/claim")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:operate')")
    public CommonResult<Boolean> claim(@PathVariable("id") @Positive Long id) {
        service.claim(id); return success(true);
    }
}
