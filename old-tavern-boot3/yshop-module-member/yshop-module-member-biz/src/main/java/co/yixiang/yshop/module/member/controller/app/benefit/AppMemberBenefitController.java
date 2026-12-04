package co.yixiang.yshop.module.member.controller.app.benefit;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.member.service.benefit.MemberBenefitSummaryService;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberBenefitSummaryDTO;
import co.yixiang.yshop.module.member.service.benefit.MemberCouponExpiryService;
import co.yixiang.yshop.module.member.service.benefit.MemberExpirySubscriptionService;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO;
import jakarta.validation.Valid;
import java.util.List;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.member.service.benefit.MemberConsumptionQueryService;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @RequestMapping("/member/benefit")
public class AppMemberBenefitController {
    @Resource private co.yixiang.yshop.module.member.service.benefit.MemberExpiryOverviewService expiryOverview;

    @GetMapping("/expiry-overview") @PreAuthenticated
    public CommonResult<co.yixiang.yshop.module.member.service.benefit.MemberExpiryOverviewService.Overview> expiryOverview() {
        return success(expiryOverview.get(getLoginUserId()));
    }

    @Resource private MemberBenefitSummaryService memberBenefitSummaryService;
    @Resource private MemberCouponExpiryService memberCouponExpiryService;
    @Resource private MemberExpirySubscriptionService memberExpirySubscriptionService;
    @Resource private MemberConsumptionQueryService memberConsumptionQueryService;
    @Resource private co.yixiang.yshop.module.member.service.benefit.MemberOperationService operations;
    @Resource private co.yixiang.yshop.module.member.dal.mysql.operation.MemberPointLogMapper pointLogs;

    @GetMapping("/operation") @PreAuthenticated
    public CommonResult<java.util.Map<String, Object>> operation() { return success(operations.get(getLoginUserId(), true)); }
    @GetMapping("/points") @PreAuthenticated
    public CommonResult<PageResult<co.yixiang.yshop.module.member.dal.dataobject.operation.MemberPointLogDO>> points(@Valid PageParam page) {
        return success(pointLogs.selectPage(page, new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<co.yixiang.yshop.module.member.dal.dataobject.operation.MemberPointLogDO>()
                .eq(co.yixiang.yshop.module.member.dal.dataobject.operation.MemberPointLogDO::getMemberId, getLoginUserId()).orderByDesc(co.yixiang.yshop.module.member.dal.dataobject.operation.MemberPointLogDO::getId)));
    }

    @GetMapping("/consumption/page") @PreAuthenticated
    public CommonResult<PageResult<MemberConsumptionQueryService.Consumption>> consumptionPage(@Valid PageParam page) {
        return success(memberConsumptionQueryService.getPage(getLoginUserId(), page));
    }
    @GetMapping("/summary") @PreAuthenticated
    public CommonResult<MemberBenefitSummaryDTO> summary() {
        var summary = memberBenefitSummaryService.getSummary(getLoginUserId());
        summary.setTags(java.util.List.of());
        return success(summary);
    }
    @GetMapping("/coupon-expiry-reminders") @PreAuthenticated
    public CommonResult<List<MemberGiftExpiryReminderDTO>> couponExpiryReminders() {
        return success(memberCouponExpiryService.getReminders(null, getLoginUserId()));
    }
    @GetMapping("/expiry-subscription") @PreAuthenticated
    public CommonResult<MemberExpirySubscriptionService.Preferences> expirySubscription() {
        return success(memberExpirySubscriptionService.get(getLoginUserId()));
    }
    @PutMapping("/expiry-subscription") @PreAuthenticated
    public CommonResult<Boolean> saveExpirySubscription(@Valid @RequestBody MemberExpirySubscriptionReqVO request) {
        memberExpirySubscriptionService.save(getLoginUserId(), request);
        return success(true);
    }
}
