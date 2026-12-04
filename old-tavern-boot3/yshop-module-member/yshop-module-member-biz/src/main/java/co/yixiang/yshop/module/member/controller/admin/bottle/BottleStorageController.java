package co.yixiang.yshop.module.member.controller.admin.bottle;

import co.yixiang.yshop.framework.common.pojo.*;
import co.yixiang.yshop.module.member.dal.dataobject.bottle.BottleWithdrawalDO;
import co.yixiang.yshop.module.member.service.bottle.BottleStorageService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @RequestMapping("/member/bottle-storage") @Validated
@PreAuthorize("@ss.hasPermission('member:bottle-storage:manage') && @ss.hasAnyRoles('super_admin', 'manager')")
public class BottleStorageController {
    @Resource private BottleStorageService service;
    @GetMapping("/members") public CommonResult<List<BottleStorageService.Member>> members(@RequestParam @NotBlank @Size(max=32) String keyword) { return success(service.search(keyword)); }
    @GetMapping("/page") public CommonResult<PageResult<BottleStorageService.AdminItem>> page(@RequestParam @Positive Long memberId, @Valid PageParam page) { return success(service.adminList(memberId, page)); }
    @GetMapping("/history") public CommonResult<PageResult<BottleWithdrawalDO>> history(@RequestParam @Positive Long memberId, @RequestParam @Positive Long storageId, @Valid PageParam page) { return success(service.history(memberId, storageId, page)); }
    @PostMapping("/create") public CommonResult<Long> create(@Valid @RequestBody BottleStorageService.Create req) { return success(service.create(req, getLoginUserId())); }
    @PostMapping("/withdraw") public CommonResult<Long> withdraw(@Valid @RequestBody BottleStorageService.Withdraw req) { return success(service.withdraw(req, getLoginUserId())); }
}
