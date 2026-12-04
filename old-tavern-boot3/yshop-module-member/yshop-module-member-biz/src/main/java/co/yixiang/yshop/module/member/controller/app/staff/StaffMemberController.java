package co.yixiang.yshop.module.member.controller.app.staff;

import cn.hutool.core.util.StrUtil;
import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberLevelMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberTagMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.member.service.benefit.MemberBenefitSummaryService;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberBenefitSummaryDTO;
import co.yixiang.yshop.module.member.service.benefit.MemberGiftService;
import co.yixiang.yshop.module.member.service.benefit.MemberCouponExpiryService;
import co.yixiang.yshop.module.member.service.benefit.MemberConsumptionQueryService;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import jakarta.validation.Valid;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.member.enums.ErrorCodeConstants.USER_NOT_EXISTS;

/** 员工端会员识别；手机号仅返回脱敏结果。 */
@RestController
@RequestMapping("/staff/member")
public class StaffMemberController {
    @Resource private MemberUserMapper memberUserMapper;
    @Resource private MemberGiftMapper memberGiftMapper;
    @Resource private MemberLevelMapper memberLevelMapper;
    @Resource private MemberTagMapper memberTagMapper;
    @Resource private MemberBenefitSummaryService memberBenefitSummaryService;
    @Resource private MemberGiftService memberGiftService;
    @Resource private MemberCouponExpiryService memberCouponExpiryService;
    @Resource private MemberConsumptionQueryService memberConsumptionQueryService;
    @Resource private co.yixiang.yshop.module.member.service.benefit.MemberOperationService operations;

    @GetMapping("/consumption/page") @PreAuthenticated
    public CommonResult<PageResult<MemberConsumptionQueryService.Consumption>> consumptionPage(@RequestParam String memberCode, @Valid PageParam page) {
        MemberUserDO member = memberUserMapper.selectByMemberCode(memberCode);
        if (member == null) throw exception(USER_NOT_EXISTS);
        return success(memberConsumptionQueryService.getPage(member.getId(), page));
    }

    @GetMapping("/coupon-expiry-reminders") @PreAuthenticated
    public CommonResult<List<MemberGiftExpiryReminderDTO>> couponExpiryReminders(@RequestParam(required = false) Integer days) {
        return success(memberCouponExpiryService.getReminders(days, null));
    }

    @GetMapping("/expiry-reminders") @PreAuthenticated
    public CommonResult<List<MemberGiftExpiryReminderDTO>> expiryReminders(@RequestParam(required = false) Integer days) {
        return success(memberGiftService.getExpiryReminders(days));
    }
    @GetMapping("/operation-reminders") @PreAuthenticated
    public CommonResult<List<co.yixiang.yshop.module.member.service.benefit.MemberOperationService.ExpiryReminder>> operationReminders(@RequestParam(required = false) Integer days) {
        return success(operations.reminders(days));
    }

    @GetMapping("/birthday-gifts") @PreAuthenticated
    public CommonResult<List<MemberBenefitSummaryDTO.Gift>> birthdayGifts(@RequestParam String memberCode) {
        MemberUserDO member = memberUserMapper.selectByMemberCode(memberCode);
        if (member == null) throw exception(USER_NOT_EXISTS);
        return success(memberBenefitSummaryService.getSummary(member.getId()).getBirthdayGifts());
    }

    @GetMapping("/find") @PreAuthenticated
    public CommonResult<Map<String, Object>> find(@RequestParam(required = false) String mobile,
                                                   @RequestParam(required = false) String memberCode) {
        MemberUserDO member = StrUtil.isNotBlank(memberCode) ? memberUserMapper.selectByMemberCode(memberCode)
                : StrUtil.isNotBlank(mobile) ? memberUserMapper.selectByMobile(mobile) : null;
        if (member == null) throw exception(USER_NOT_EXISTS);
        List<co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO> activeGifts = memberGiftMapper.selectActiveByMemberId(member.getId());
        BigDecimal remain = activeGifts.stream()
                .map(gift -> gift.getRemainAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("memberId", member.getId()); result.put("memberCode", member.getMemberCode());
        result.put("nickname", member.getNickname()); result.put("mobile", maskMobile(member.getMobile()));
        result.put("levelName", member.getLevelId() == null ? null : java.util.Optional.ofNullable(memberLevelMapper.selectById(member.getLevelId())).map(level -> level.getName()).orElse(null));
        result.put("tags", memberTagMapper.selectListByMemberId(member.getId()).stream().map(tag -> tag.getTag()).toList());
        var serviceCard = operations.get(member.getId(), false);
        result.put("levelName", serviceCard.get("levelName")); result.put("discount", serviceCard.get("discount"));
        result.put("expireTime", serviceCard.get("expireTime")); result.put("points", serviceCard.get("points"));
        result.put("giftRemain", remain);
        result.put("expiringGifts", activeGifts.stream().filter(gift -> gift.getExpireTime() != null && !gift.getExpireTime().isAfter(LocalDateTime.now().plusDays(7))).toList());
        return success(result);
    }

    private String maskMobile(String mobile) { return StrUtil.length(mobile) == 11 ? mobile.substring(0, 3) + "****" + mobile.substring(7) : ""; }
}
