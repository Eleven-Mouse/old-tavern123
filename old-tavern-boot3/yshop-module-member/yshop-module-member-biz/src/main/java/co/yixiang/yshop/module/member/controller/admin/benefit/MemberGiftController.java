package co.yixiang.yshop.module.member.controller.admin.benefit;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberGiftCreateReqVO;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberGiftPageReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.service.benefit.MemberGiftService;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberTagDO;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberTagSetReqVO;
import java.util.List;
import java.time.LocalDateTime;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberLevelDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberLevelMapper;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberLevelSaveReqVO;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberBenefitLogPageReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitConfigDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitConfigMapper;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberBenefitConfigSaveReqVO;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberDrinkBenefitSaveReqVO;
import co.yixiang.yshop.module.member.service.benefit.MemberBenefitSummaryService;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberBenefitSummaryDTO;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO;
import co.yixiang.yshop.module.member.service.benefit.MemberCouponExpiryService;
import co.yixiang.yshop.module.member.service.benefit.MemberExpiryNoticeService;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberExpiryNoticeDO;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.module.member.service.benefit.MemberConsumptionQueryService;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberConsumptionPageReqVO;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.member.enums.ErrorCodeConstants.MEMBER_DRINK_BENEFIT_CONFIG_NOT_EXISTS;

@RestController @RequestMapping("/member/gift")
public class MemberGiftController {
    @Resource private MemberGiftService memberGiftService;
    @Resource private MemberLevelMapper memberLevelMapper;
    @Resource private MemberBenefitLogMapper memberBenefitLogMapper;
    @Resource private MemberBenefitConfigMapper memberBenefitConfigMapper;
    @Resource private MemberBenefitSummaryService memberBenefitSummaryService;
    @Resource private MemberCouponExpiryService memberCouponExpiryService;
    @Resource private MemberExpiryNoticeService memberExpiryNoticeService;
    @Resource private MemberConsumptionQueryService memberConsumptionQueryService;

    @GetMapping("/consumption/page") @PreAuthorize("@ss.hasPermission('member:gift:query')")
    public CommonResult<PageResult<MemberConsumptionQueryService.Consumption>> consumptionPage(@Valid MemberConsumptionPageReqVO page) {
        return success(memberConsumptionQueryService.getPage(page.getMemberId(), page));
    }
    @PostMapping("/create") @Operation(summary = "登记会员促销权益额度")
    @PreAuthorize("@ss.hasPermission('member:gift:create')")
    public CommonResult<Long> create(@Valid @RequestBody MemberGiftCreateReqVO reqVO) { return success(memberGiftService.createGift(reqVO)); }
    @GetMapping("/page") @Operation(summary = "会员促销权益额度分页")
    @PreAuthorize("@ss.hasPermission('member:gift:query')")
    public CommonResult<PageResult<MemberGiftDO>> page(@Valid MemberGiftPageReqVO reqVO) { return success(memberGiftService.getGiftPage(reqVO)); }
    @GetMapping("/benefit-log") @PreAuthorize("@ss.hasPermission('member:gift:query')")
    public CommonResult<PageResult<MemberBenefitLogDO>> benefitLog(@Valid MemberBenefitLogPageReqVO reqVO) { return success(memberBenefitLogMapper.selectPage(reqVO)); }
    @GetMapping("/tags") @PreAuthorize("@ss.hasPermission('member:tag:query')")
    public CommonResult<List<MemberTagDO>> tags(@RequestParam Long memberId) { return success(memberGiftService.getTags(memberId)); }
    @PostMapping("/tag/set") @PreAuthorize("@ss.hasPermission('member:tag:set')")
    public CommonResult<Boolean> setTags(@Valid @RequestBody MemberTagSetReqVO reqVO) { memberGiftService.setTags(reqVO); return success(true); }
    @GetMapping("/expiring") @Operation(summary = "获得即将到期的促销权益")
    @PreAuthorize("@ss.hasPermission('member:gift:query')")
    public CommonResult<List<MemberGiftDO>> expiring(@RequestParam(defaultValue = "7") Integer days) {
        if (days != 1 && days != 3 && days != 7) { days = 7; }
        LocalDateTime start = LocalDateTime.now().plusDays(days).toLocalDate().atStartOfDay();
        return success(memberGiftService.getExpiringGifts(start, start.plusDays(1)));
    }
    @GetMapping("/expiry-reminders") @PreAuthorize("@ss.hasPermission('member:gift:query')")
    public CommonResult<List<MemberGiftExpiryReminderDTO>> expiryReminders(@RequestParam(required = false) Integer days) {
        return success(memberGiftService.getExpiryReminders(days));
    }
    @GetMapping("/coupon-expiry-reminders") @PreAuthorize("@ss.hasPermission('member:gift:query')")
    public CommonResult<List<MemberGiftExpiryReminderDTO>> couponExpiryReminders(@RequestParam(required = false) Integer days) {
        return success(memberCouponExpiryService.getReminders(days, null));
    }
    @GetMapping("/expiry-notice-config") @PreAuthorize("@ss.hasPermission('member:gift:query')")
    public CommonResult<MemberExpiryNoticeService.ChannelStatus> expiryNoticeConfig() {
        return success(memberExpiryNoticeService.getChannelStatus());
    }
    @GetMapping("/expiry-notice-log") @PreAuthorize("@ss.hasPermission('member:gift:query')")
    public CommonResult<PageResult<MemberExpiryNoticeDO>> expiryNoticeLog(@Valid PageParam page) {
        return success(memberExpiryNoticeService.getPage(page));
    }
    @GetMapping("/level/list") @PreAuthorize("@ss.hasPermission('member:level:query')")
    public CommonResult<List<MemberLevelDO>> levels() { return success(memberLevelMapper.selectList()); }
    @PostMapping("/level/save") @PreAuthorize("@ss.hasPermission('member:level:save')")
    public CommonResult<Long> saveLevel(@Valid @RequestBody MemberLevelSaveReqVO reqVO) {
        MemberLevelDO level = new MemberLevelDO(); level.setId(reqVO.getId()); level.setName(reqVO.getName()); level.setLevel(reqVO.getLevel()); level.setDiscount(reqVO.getDiscount()); level.setIcon(reqVO.getIcon()); level.setUpgradeCondition(reqVO.getUpgradeCondition()); level.setRemark(reqVO.getRemark());
        if (level.getId() == null) memberLevelMapper.insert(level); else memberLevelMapper.updateById(level);
        return success(level.getId());
    }
    @GetMapping("/benefit/list") @PreAuthorize("@ss.hasPermission('member:benefit:query')")
    public CommonResult<List<MemberBenefitConfigDO>> benefitList() { return success(memberBenefitConfigMapper.selectList()); }
    @GetMapping("/summary") @PreAuthorize("@ss.hasPermission('member:gift:query')")
    public CommonResult<MemberBenefitSummaryDTO> summary(@RequestParam Long memberId) { return success(memberBenefitSummaryService.getSummary(memberId)); }
    @PostMapping("/benefit/save") @PreAuthorize("@ss.hasPermission('member:benefit:save')")
    public CommonResult<Long> saveBenefit(@Valid @RequestBody MemberBenefitConfigSaveReqVO reqVO) {
        MemberBenefitConfigDO config = new MemberBenefitConfigDO();
        config.setId(reqVO.getId()); config.setBenefitType(reqVO.getBenefitType()); config.setName(reqVO.getName());
        config.setContent(reqVO.getContent()); config.setBirthdayGiftAmount(reqVO.getBirthdayGiftAmount());
        config.setBirthdayValidDays(reqVO.getBirthdayValidDays()); config.setStatus(reqVO.getStatus()); config.setSort(reqVO.getSort());
        if (config.getId() == null) memberBenefitConfigMapper.insert(config); else memberBenefitConfigMapper.updateById(config);
        return success(config.getId());
    }
    @PostMapping("/benefit/drink/save") @PreAuthorize("@ss.hasPermission('member:benefit:save')")
    public CommonResult<Long> saveDrinkBenefit(@Valid @RequestBody MemberDrinkBenefitSaveReqVO reqVO) {
        MemberBenefitConfigDO config = reqVO.getId() == null ? new MemberBenefitConfigDO() : memberBenefitConfigMapper.selectById(reqVO.getId());
        if (config == null || (config.getId() != null && !Integer.valueOf(2).equals(config.getBenefitType()))) {
            throw exception(MEMBER_DRINK_BENEFIT_CONFIG_NOT_EXISTS);
        }
        config.setBenefitType(2); config.setName(reqVO.getName()); config.setContent(reqVO.getContent());
        config.setDrinkProductId(reqVO.getDrinkProductId()); config.setStatus(reqVO.getStatus()); config.setSort(reqVO.getSort());
        if (config.getId() == null) memberBenefitConfigMapper.insert(config); else memberBenefitConfigMapper.updateById(config);
        return success(config.getId());
    }
}
