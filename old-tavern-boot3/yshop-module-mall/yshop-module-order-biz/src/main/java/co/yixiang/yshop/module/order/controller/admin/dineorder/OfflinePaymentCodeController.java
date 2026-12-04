package co.yixiang.yshop.module.order.controller.admin.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.service.dineorder.OfflinePaymentCodeQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/dine-order/offline-payment-code")
@RequiredArgsConstructor
public class OfflinePaymentCodeController {
    private final OfflinePaymentCodeQueryService service;

    @GetMapping
    @PreAuthorize("@ss.hasPermission('order:dine-order:settle') or @ss.hasPermission('order:payment-code:manage')")
    public CommonResult<String> get(@RequestParam("orderId") Long orderId) {
        return success(service.getForOrder(orderId));
    }
}
