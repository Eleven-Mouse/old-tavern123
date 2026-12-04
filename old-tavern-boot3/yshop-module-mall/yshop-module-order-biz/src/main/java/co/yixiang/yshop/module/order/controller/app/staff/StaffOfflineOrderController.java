package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.service.dineorder.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @Validated @RequiredArgsConstructor
@RequestMapping("/staff/offline-order")
@PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:create')")
public class StaffOfflineOrderController {
    private final StaffOfflineOrderService service;
    private final StaffDineOrderAccessService access;
    @PostMapping("/context/{tableId}")
    public CommonResult<Map<String, Object>> context(@PathVariable Long tableId) {
        access.requireTable(tableId); return success(service.context(getLoginUserId(), tableId));
    }
    @PostMapping("/v2/submit")
    @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:create')")
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public CommonResult<Map<String, Object>> submitV2(@Valid @RequestBody StaffOfflineOrderService.Submission req) {
        access.requireSubmission(req.getOrder().getTableId(), req.getTargetOrderId() != null);
        if (req.getTargetOrderId() != null) access.requireOrder(req.getTargetOrderId()); return success(service.submitV2(getLoginUserId(), req));
    }
    @PostMapping("/submit")
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public CommonResult<Map<String, Object>> submit(@Valid @RequestBody StaffOfflineOrderService.Submission req) {
        access.requireSubmission(req.getOrder().getTableId(), req.getTargetOrderId() != null);
        if (req.getTargetOrderId() != null) access.requireOrder(req.getTargetOrderId()); return success(service.submit(getLoginUserId(), req));
    }
    @GetMapping("/{requestId}")
    public CommonResult<Map<String, Object>> status(@PathVariable @Pattern(regexp="[A-Za-z0-9-]{16,64}") String requestId) {
        access.requireStaff(); return success(service.status(getLoginUserId(), requestId, false));
    }
    @PostMapping("/{requestId}/cancel")
    public CommonResult<Map<String, Object>> cancel(@PathVariable @Pattern(regexp="[A-Za-z0-9-]{16,64}") String requestId) {
        access.requireStaff(); return success(service.status(getLoginUserId(), requestId, true));
    }
}
