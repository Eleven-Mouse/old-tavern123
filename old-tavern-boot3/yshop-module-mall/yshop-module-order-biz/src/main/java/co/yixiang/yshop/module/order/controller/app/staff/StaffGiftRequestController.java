package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.service.dineorder.DineGiftRequestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/staff/dine-order/{orderId}/gift-requests")
@RequiredArgsConstructor
public class StaffGiftRequestController {
    private final DineGiftRequestService service;

    @PostMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:gift-request')")
    public CommonResult<Long> request(@PathVariable Long orderId, @Valid @RequestBody DineGiftRequestService.Request req) {
        return success(service.request(orderId, req));
    }
    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<List<Map<String, Object>>> list(@PathVariable Long orderId) { return success(service.list(orderId)); }

    @PostMapping("/{requestId}/review")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:gift-approve')")
    public CommonResult<Boolean> review(@PathVariable Long orderId, @PathVariable Long requestId, @Valid @RequestBody DineGiftRequestService.Review review) {
        service.review(orderId, requestId, review); return success(true);
    }
}
