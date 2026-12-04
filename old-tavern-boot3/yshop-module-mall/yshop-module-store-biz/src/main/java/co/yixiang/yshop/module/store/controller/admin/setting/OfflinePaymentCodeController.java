package co.yixiang.yshop.module.store.controller.admin.setting;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.store.service.setting.OfflinePaymentCodeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController("storeOfflinePaymentCodeController")
@RequestMapping("/store/offline-payment-code")
@RequiredArgsConstructor
@Validated
public class OfflinePaymentCodeController {
    private final OfflinePaymentCodeService service;

    @GetMapping
    @PreAuthorize("@ss.hasPermission('store:shop:update')")
    public CommonResult<String> get(@RequestParam("shopId") @NotNull Long shopId) {
        return success(service.getForAdmin(shopId));
    }

    @PutMapping
    @PreAuthorize("@ss.hasPermission('store:shop:update')")
    public CommonResult<Boolean> save(@Valid @RequestBody SaveReq req) {
        service.save(req.shopId, req.codeUrl == null ? "" : req.codeUrl.trim());
        return success(true);
    }

    @Data
    public static class SaveReq {
        @NotNull private Long shopId;
        @Size(max = 60000) private String codeUrl;
    }
}
