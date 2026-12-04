package co.yixiang.yshop.module.voucher.controller.app;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.voucher.controller.vo.VoucherCheckReqVO;
import co.yixiang.yshop.module.voucher.dal.dataobject.*;
import co.yixiang.yshop.module.voucher.service.VoucherService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @RequestMapping("/staff/voucher") @Validated
public class StaffVoucherController {
    @Resource private VoucherService voucherService;
    @Resource private co.yixiang.yshop.module.voucher.service.VoucherStaffOrderAccessService access;
    @PostMapping("/pre-check") @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated() and @ss.hasPermission('voucher:check')") @Operation(summary = "验券预校验")
    public CommonResult<VoucherCheckDO> preCheck(@Valid @RequestBody VoucherCheckReqVO reqVO) {
        access.requireOrder(co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUser(),reqVO.getOrderId());
        return success(voucherService.preCheck(reqVO, getLoginUserId()));
    }
    @PostMapping("/check") @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated() and @ss.hasPermission('voucher:check')") @Operation(summary = "核销券")
    public CommonResult<VoucherRedeemLogDO> check(@Valid @RequestBody VoucherCheckReqVO reqVO) {
        access.requireOrder(co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUser(),reqVO.getOrderId());
        return success(voucherService.check(reqVO, getLoginUserId()));
    }
    @GetMapping("/history") @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated() and @ss.hasPermission('voucher:history')") @Operation(summary = "当日核销记录")
    public CommonResult<List<VoucherRedeemLogDO>> history() { return success(voucherService.getTodayHistory(getLoginUserId())); }
}
