package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService;
import co.yixiang.yshop.module.order.controller.app.staff.StaffCustomerAttributionController.CodeRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/customer-attribution")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class CustomerAttributionController {
    private final CustomerAttributionService attribution;
    @GetMapping("/mine") public CommonResult<CustomerAttributionService.OwnerView> mine() { return success(attribution.mine()); }
    @PostMapping("/preview") public CommonResult<CustomerAttributionService.InvitationPreview> preview(@Valid @RequestBody CodeRequest req) { return success(attribution.preview(req.token())); }
    @PostMapping("/bind") public CommonResult<CustomerAttributionService.OwnerView> bind(@Valid @RequestBody CodeRequest req) { return success(attribution.bind(req.token())); }
}
