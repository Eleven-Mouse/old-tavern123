package co.yixiang.yshop.module.order.controller.app.production;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.*;
import co.yixiang.yshop.module.order.service.production.DineProductionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/staff/production/orders")
@RequiredArgsConstructor
public class StaffProductionController {
    private final DineProductionService service;

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<List<Map<String, Object>>> progress(@PathVariable Long id) {
        return success(service.progress(id));
    }

    @PostMapping("/{id}/progress")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:production')")
    public CommonResult<Boolean> produce(@PathVariable Long id, @Valid @RequestBody ProductionRequest req) {
        service.produce(id, getLoginUserId(), req);
        return success(true);
    }

    @PostMapping("/{id}/serve-item")
    @PreAuthorize("isAuthenticated() and (@ss.hasPermission('order:dine-order:serve') or @ss.hasPermission('order:dine-order:operate'))")
    public CommonResult<Boolean> serveItem(@PathVariable Long id, @Valid @RequestBody ServingRequest req) {
        service.serve(id, getLoginUserId(), req);
        return success(true);
    }

    @PostMapping("/{id}/state")
    @PreAuthorize("isAuthenticated() and ((#req.targetState == 20 and @ss.hasPermission('order:dine-order:production')) or (#req.targetState != 20 and (@ss.hasPermission('order:dine-order:operate') or (@ss.hasPermission('order:dine-order:serve') and (#req.targetState == 50 or #req.targetState == 60)))))")
    public CommonResult<Boolean> state(@PathVariable Long id, @Valid @RequestBody DineOrderStateReqVO req) {
        service.advance(id, getLoginUserId(), req);
        return success(true);
    }

    @PostMapping("/{id}/item-op")
    @PreAuthorize("isAuthenticated() and (@ss.hasPermission('order:dine-order:operate') or (@ss.hasPermission('order:dine-order:edit') and (#req.op.equalsIgnoreCase('EXCHANGE') or #req.op.equalsIgnoreCase('REMARK'))) or (@ss.hasPermission('order:dine-order:gift-approve') and #req.op.equalsIgnoreCase('GIFT')) or (@ss.hasPermission('order:dine-order:refund') and #req.op.equalsIgnoreCase('REFUND')))")
    public CommonResult<Boolean> item(@PathVariable Long id, @Valid @RequestBody DineOrderItemOpReqVO req) {
        service.operate(id, getLoginUserId(), req);
        return success(true);
    }

    @PostMapping("/{id}/item-op-v2")
    @PreAuthorize("isAuthenticated() and (@ss.hasPermission('order:dine-order:operate') or (@ss.hasPermission('order:dine-order:edit') and (#req.op.equalsIgnoreCase('EXCHANGE') or #req.op.equalsIgnoreCase('REMARK'))) or (@ss.hasPermission('order:dine-order:gift-approve') and #req.op.equalsIgnoreCase('GIFT')) or (@ss.hasPermission('order:dine-order:refund') and #req.op.equalsIgnoreCase('REFUND')))")
    public CommonResult<Boolean> adjust(@PathVariable Long id, @Valid @RequestBody ItemAdjustmentRequest req) {
        service.adjust(id, getLoginUserId(), req);
        return success(true);
    }

    @PostMapping("/{id}/drink-benefit/redeem")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:operate')")
    public CommonResult<Boolean> gift(@PathVariable Long id, @Valid @RequestBody DineDrinkBenefitRedeemReqVO req) {
        service.redeem(id, getLoginUserId(), req);
        return success(true);
    }
}

