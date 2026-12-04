package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitConfigDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberLevelDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitConfigMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberLevelMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberTagMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberBenefitSummaryDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.member.enums.ErrorCodeConstants.USER_NOT_EXISTS;

@Service
public class MemberBenefitSummaryService {
    @Resource private MemberUserMapper memberUserMapper;
    @Resource private MemberLevelMapper memberLevelMapper;
    @Resource private MemberGiftMapper memberGiftMapper;
    @Resource private MemberTagMapper memberTagMapper;
    @Resource private MemberBenefitConfigMapper memberBenefitConfigMapper;
    @Resource private co.yixiang.yshop.module.member.dal.mysql.operation.MemberQualificationMapper qualifications;

    public MemberBenefitSummaryDTO getSummary(Long memberId) {
        MemberUserDO member = memberUserMapper.selectById(memberId);
        if (member == null) throw exception(USER_NOT_EXISTS);
        List<MemberGiftDO> activeGifts = memberGiftMapper.selectActiveByMemberId(memberId);
        MemberBenefitSummaryDTO result = new MemberBenefitSummaryDTO();
        result.setMemberId(member.getId()); result.setMemberCode(member.getMemberCode()); result.setNickname(member.getNickname());
        MemberLevelDO level = member.getLevelId() == null ? null : memberLevelMapper.selectById(member.getLevelId());
        result.setLevelName(level == null ? "普通会员" : level.getName());
        result.setDiscount(level == null || level.getDiscount() == null ? BigDecimal.ONE : level.getDiscount());
        var qualification = qualifications.selectById(memberId);
        if (qualification != null) {
            boolean active = qualification.getExpireTime() == null || qualification.getExpireTime().isAfter(LocalDateTime.now());
            result.setLevelName(active ? qualification.getLevelName() : "普通会员");
            result.setDiscount(active ? qualification.getDiscount() : BigDecimal.ONE);
        }
        result.setGiftRemain(activeGifts.stream().map(MemberGiftDO::getRemainAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        result.setTags(memberTagMapper.selectListByMemberId(memberId).stream().map(tag -> tag.getTag()).toList());
        result.setExpiringGifts(activeGifts.stream().filter(gift -> gift.getExpireTime() != null && !gift.getExpireTime().isAfter(LocalDateTime.now().plusDays(7))).map(gift -> {
            MemberBenefitSummaryDTO.Gift item = new MemberBenefitSummaryDTO.Gift();
            item.setRemainAmount(gift.getRemainAmount()); item.setExpireTime(gift.getExpireTime()); return item;
        }).toList());
        result.setBirthdayGifts(activeGifts.stream().filter(gift -> Integer.valueOf(4).equals(gift.getSource())).map(gift -> {
            MemberBenefitSummaryDTO.Gift item = new MemberBenefitSummaryDTO.Gift();
            item.setRemainAmount(gift.getRemainAmount()); item.setExpireTime(gift.getExpireTime());
            item.setReason(gift.getReason()); return item;
        }).toList());
        result.setBenefits(memberBenefitConfigMapper.selectList().stream().filter(config -> Integer.valueOf(1).equals(config.getStatus()))
                .sorted(Comparator.comparing(MemberBenefitConfigDO::getSort)).map(config -> {
                    MemberBenefitSummaryDTO.Benefit item = new MemberBenefitSummaryDTO.Benefit();
                    item.setType(config.getBenefitType()); item.setName(config.getName()); item.setContent(config.getContent()); return item;
                }).toList());
        return result;
    }
}
