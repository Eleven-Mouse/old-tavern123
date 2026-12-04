package co.yixiang.yshop.module.store.controller.admin.setting;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.store.dal.dataobject.setting.StoreOperationSettingDO;
import co.yixiang.yshop.module.store.service.setting.StoreOperationSettingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/store/operation-setting")
@RequiredArgsConstructor
@Validated
public class StoreOperationSettingController {
    private final StoreOperationSettingService service;

    @GetMapping
    @PreAuthorize("@ss.hasPermission('store:shop:update')")
    public CommonResult<StoreOperationSettingDO> get(@RequestParam @NotNull Long shopId) { return success(service.get(shopId)); }

    @PutMapping
    @PreAuthorize("@ss.hasPermission('store:shop:update')")
    public CommonResult<Boolean> save(@Valid @RequestBody StoreOperationSettingSaveReqVO req) { service.save(req); return success(true); }
}
