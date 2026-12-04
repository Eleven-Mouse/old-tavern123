package co.yixiang.yshop.module.member.controller.admin.operation;

import co.yixiang.yshop.framework.common.pojo.*;
import co.yixiang.yshop.module.member.controller.admin.user.vo.UserPageReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.operation.*;
import co.yixiang.yshop.module.member.dal.mysql.operation.*;
import co.yixiang.yshop.module.member.service.benefit.MemberOperationService;
import co.yixiang.yshop.module.member.service.benefit.MemberPointService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/member/operation")
public class MemberOperationController {
    @Resource private MemberOperationService service;
    @Resource private MemberPointService points;
    @Resource private MemberOperationMapper operations;
    @Resource private MemberPointLogMapper pointLogs;

    @GetMapping("/page") @PreAuthorize("@ss.hasPermission('member:user:query')")
    public CommonResult<PageResult<Map<String, Object>>> page(@Valid UserPageReqVO page, Long levelId, String tag, Boolean expiring) {
        return success(service.page(page, levelId, tag, expiring));
    }
    @GetMapping("/get") @PreAuthorize("@ss.hasPermission('member:user:query')")
    public CommonResult<Map<String, Object>> get(@RequestParam Long memberId) { return success(service.get(memberId, false)); }
    @PostMapping("/submit") @PreAuthorize("@ss.hasPermission('member:operation:create')")
    public CommonResult<Long> submit(@Valid @RequestBody MemberOperationReqVO req) { return success(service.submit(req, getLoginUserId())); }
    @PostMapping("/submit-v2") @PreAuthorize("@ss.hasPermission('member:operation:create')")
    public CommonResult<Long> submitIndependent(@Valid @RequestBody MemberOperationReqVO req) { return success(service.submitIndependent(req, getLoginUserId())); }
    @GetMapping("/history") @PreAuthorize("@ss.hasPermission('member:user:query')")
    public CommonResult<PageResult<MemberOperationDO>> history(@RequestParam Long memberId, @Valid PageParam page) {
        return success(operations.selectPage(page, new LambdaQueryWrapper<MemberOperationDO>().eq(MemberOperationDO::getMemberId, memberId).orderByDesc(MemberOperationDO::getId)));
    }
    @GetMapping("/reminders") @PreAuthorize("@ss.hasPermission('member:gift:query')")
    public CommonResult<java.util.List<MemberOperationService.ExpiryReminder>> reminders(Integer days) { return success(service.reminders(days)); }
    @GetMapping("/points") @PreAuthorize("@ss.hasPermission('member:user:query')")
    public CommonResult<PageResult<MemberPointLogDO>> points(@RequestParam Long memberId, @Valid PageParam page) {
        return success(pointLogs.selectPage(page, new LambdaQueryWrapper<MemberPointLogDO>().eq(MemberPointLogDO::getMemberId, memberId).orderByDesc(MemberPointLogDO::getId)));
    }
    public record Revoke(@NotNull Long memberId, @NotNull Long grantId, @Positive long points,
                         @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,40}") String requestId, @NotBlank @Size(max = 200) String reason) {}
    @PostMapping("/points/revoke") @PreAuthorize("@ss.hasPermission('member:point:revoke')")
    public CommonResult<Boolean> revoke(@Valid @RequestBody Revoke req) {
        points.revoke(req.memberId(), req.grantId(), req.points(), "revoke_" + req.requestId(), req.reason(), getLoginUserId()); return success(true);
    }
    public record PointExpiry(@NotNull Long memberId, @NotNull Long grantId,
                              @NotNull java.time.LocalDateTime expireTime, @NotBlank @Size(max = 200) String reason) {}

    @PostMapping("/points/expiry") @PreAuthorize("@ss.hasRole('super_admin')")
    public CommonResult<Boolean> setPointExpiry(@Valid @RequestBody PointExpiry req) {
        points.setExpiry(req.memberId(), req.grantId(), req.expireTime(), req.reason(), getLoginUserId());
        return success(true);
    }

    @PostMapping("/points/prepare-history") @PreAuthorize("@ss.hasRole('super_admin')")
    public CommonResult<Boolean> preparePointHistory(@RequestParam Long memberId) {
        points.prepareHistory(memberId);
        return success(true);
    }
    public record Refund(@NotNull Long operationId, @NotNull @Min(0) Integer version,
                         @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,40}") String requestId,
                         @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) java.math.BigDecimal amount,
                         @Size(max = 100) String receipt, boolean actualRefundConfirmed,
                         boolean cancelQualification, boolean revokeUnused, @NotBlank @Size(max = 200) String reason) {}
    @PostMapping("/refund") @PreAuthorize("@ss.hasPermission('member:operation:refund')")
    public CommonResult<Long> refund(@Valid @RequestBody Refund req) { return success(service.refund(req, getLoginUserId())); }
    @GetMapping("/refund-remaining") @PreAuthorize("@ss.hasPermission('member:operation:refund')")
    public CommonResult<java.math.BigDecimal> refundRemaining(@RequestParam @Positive Long operationId) { return success(service.refundRemaining(operationId)); }
}
