package co.yixiang.yshop.module.order.controller.app.production;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.service.production.DineTableProductionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/staff/production/tables/{tableId}")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated() and (@ss.hasPermission('order:dine-order:serve') or @ss.hasPermission('order:dine-order:operate'))")
public class StaffTableServingController {
    private final DineTableProductionService service;

    @GetMapping("/serving-context")
    public CommonResult<DineTableProductionService.ServingContext> context(@PathVariable Long tableId) {
        return success(service.servingContext(tableId));
    }

    @PostMapping("/serve-all")
    public CommonResult<DineTableProductionService.Result> serve(@PathVariable Long tableId,
                                                                  @Valid @RequestBody TableServingRequest request) {
        return success(service.serve(tableId, request));
    }
}
