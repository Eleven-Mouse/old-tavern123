package co.yixiang.yshop.module.store.controller.admin.setting;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.store.service.setting.StoreBusinessScheduleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/store/business-schedule")
@RequiredArgsConstructor
@Validated
public class StoreBusinessScheduleController {
    private final StoreBusinessScheduleService service;

    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('store:shop:update')")
    public CommonResult<StoreBusinessScheduleVO> get(@RequestParam @Positive Long shopId) { return success(service.get(shopId)); }

    @PutMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('store:shop:update')")
    public CommonResult<Boolean> save(@Valid @RequestBody StoreBusinessScheduleVO req) { service.save(req); return success(true); }
}
