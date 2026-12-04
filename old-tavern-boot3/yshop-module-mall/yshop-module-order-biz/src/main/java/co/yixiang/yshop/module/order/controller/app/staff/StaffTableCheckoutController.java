package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineTableSettlementReqVO;
import co.yixiang.yshop.module.order.service.dineorder.DineOrderService;
import co.yixiang.yshop.module.order.service.dineorder.DineTableCheckoutService;
import co.yixiang.yshop.module.order.service.dineorder.StaffDineOrderAccessService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/staff/dine-order/table/{tableId}/checkout")
@RequiredArgsConstructor
public class StaffTableCheckoutController {
    private final StaffDineOrderAccessService access;
    private final DineOrderService orders;
    private final DineTableCheckoutService checkout;

    @GetMapping("/preview")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:settle')")
    public CommonResult<Map<String, Object>> preview(@PathVariable Long tableId) {
        access.requireTable(tableId);
        return success(orders.tableSettlementPreview(tableId));
    }

    @PostMapping("/confirm-offline")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:settle')")
    public CommonResult<Boolean> confirm(@PathVariable Long tableId, @Valid @RequestBody DineTableSettlementReqVO req) {
        access.requireTable(tableId);
        if (!checkout.confirmOfflineIfActive(tableId, getLoginUserId(), req.getExpectedVersions()))
            orders.confirmTableOfflinePayment(tableId, getLoginUserId(), req);
        return success(true);
    }
}
