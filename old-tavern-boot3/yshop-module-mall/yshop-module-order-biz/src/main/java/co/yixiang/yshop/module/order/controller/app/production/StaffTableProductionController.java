package co.yixiang.yshop.module.order.controller.app.production;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.service.production.DineTableProductionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/staff/production")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:production') and @ss.hasPermission('order:dine-order:query-all')")
public class StaffTableProductionController {
    private final DineTableProductionService service;

    @GetMapping("/tables/{tableId}/context")
    public CommonResult<DineTableProductionService.Context> context(@PathVariable Long tableId) {
        return success(service.context(tableId));
    }

    @PostMapping("/tables/{tableId}/progress-bulk")
    public CommonResult<DineTableProductionService.Result> progress(@PathVariable Long tableId,
                                                                  @Valid @RequestBody TableProductionRequest request) {
        return success(service.progress(tableId, request));
    }

    @GetMapping("/requests/{requestId}")
    public CommonResult<DineTableProductionService.Result> result(@PathVariable String requestId) {
        return success(service.result(requestId));
    }
}
