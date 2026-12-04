package co.yixiang.yshop.module.order.controller.app.production;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.service.production.DineProductionService;
import co.yixiang.yshop.module.store.api.tablet.TabletDeviceAuthApi;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/staff/tablet/production/orders")
@RequiredArgsConstructor
public class StaffTabletProductionController {
    private final TabletDeviceAuthApi devices;
    private final DineProductionService production;

    @PostMapping("/{id}/progress")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:production')")
    public CommonResult<Boolean> produce(@PathVariable Long id, @RequestHeader("X-Tablet-Token") String token,
                                         @Valid @RequestBody ProductionRequest req) {
        Long shopId = devices.authenticate(token);
        production.produceFromTablet(id, getLoginUserId(), shopId, req);
        return success(true);
    }
}
