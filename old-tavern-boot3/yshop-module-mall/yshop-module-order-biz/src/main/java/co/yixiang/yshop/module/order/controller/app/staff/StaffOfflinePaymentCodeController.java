package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import org.springframework.security.access.prepost.PreAuthorize;
import co.yixiang.yshop.module.order.service.dineorder.OfflinePaymentCodeQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/staff/dine-order/offline-payment-code")
@RequiredArgsConstructor
public class StaffOfflinePaymentCodeController {
    private final OfflinePaymentCodeQueryService service;

    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:settle')")
    public CommonResult<String> get(@RequestParam("orderId") Long orderId) {
        return success(service.getForOrder(orderId));
    }
}
