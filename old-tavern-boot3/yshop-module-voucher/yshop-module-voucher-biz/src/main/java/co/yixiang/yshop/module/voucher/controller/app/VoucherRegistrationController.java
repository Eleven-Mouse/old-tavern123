package co.yixiang.yshop.module.voucher.controller.app;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.voucher.controller.vo.VoucherRegistrationReqVO;
import co.yixiang.yshop.module.voucher.service.VoucherRegistrationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUser;

@RestController @RequiredArgsConstructor @Validated
@RequestMapping("/staff/voucher/registration")
@PreAuthorize("isAuthenticated() and @ss.hasPermission('voucher:check')")
public class VoucherRegistrationController {
    private final VoucherRegistrationService service;
    @GetMapping("/capabilities") public CommonResult<List<Map<String, Object>>> capabilities() {
        service.requireStaff(getLoginUser()); return success(service.capabilities());
    }
    @PostMapping public CommonResult<Map<String, Object>> register(@Valid @RequestBody VoucherRegistrationReqVO req) {
        return success(service.register(req, getLoginUser()));
    }
    @GetMapping("/{id}") public CommonResult<Map<String, Object>> result(@PathVariable @Size(min=1,max=64) String id) {
        return success(service.result(id, getLoginUser()));
    }
}
