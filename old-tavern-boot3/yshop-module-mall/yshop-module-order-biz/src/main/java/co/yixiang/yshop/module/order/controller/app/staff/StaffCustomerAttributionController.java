package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService;
import co.yixiang.yshop.module.system.api.social.SocialClientApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.Base64;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/staff/customer-attribution")
@RequiredArgsConstructor
@Validated
public class StaffCustomerAttributionController {
    private final CustomerAttributionService attribution;
    private final SocialClientApi social;
    @Value("${yshop.table.qrcode-env-version:formal}") private String envVersion;
    public record CodeRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{20}") String token) {}

    @PostMapping("/invitation") @PreAuthorize("isAuthenticated() and @ss.hasPermission('customer:attribution:invite')")
    public CommonResult<CustomerAttributionService.Invitation> issue(@RequestParam(required = false) @Positive Long shopId) {
        return success(attribution.issue(shopId));
    }
    @PostMapping("/code") @PreAuthorize("isAuthenticated() and @ss.hasPermission('customer:attribution:invite')")
    public CommonResult<String> code(@Valid @RequestBody CodeRequest req) {
        attribution.validateIssuedToken(req.token());
        byte[] bytes = social.getWxMaCodeUnlimitedBytes(UserTypeEnum.MEMBER.getValue(), "i=" + req.token(), "pages-user/attribution/index", envVersion);
        return success(Base64.getEncoder().encodeToString(bytes));
    }
}
