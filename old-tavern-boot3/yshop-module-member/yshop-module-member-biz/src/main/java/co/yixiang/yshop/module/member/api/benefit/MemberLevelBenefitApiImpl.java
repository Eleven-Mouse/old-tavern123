package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberLevelDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberLevelMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class MemberLevelBenefitApiImpl implements MemberLevelBenefitApi {
    @Resource private MemberUserMapper memberUserMapper;
    @Resource private MemberLevelMapper memberLevelMapper;
    @Resource private co.yixiang.yshop.module.member.dal.mysql.operation.MemberQualificationMapper qualifications;

    @Override
    public BigDecimal getDiscount(Long memberId) {
        if (memberId == null || memberId <= 0) return BigDecimal.ONE;
        var qualification = qualifications.selectById(memberId);
        if (qualification != null) return qualification.getExpireTime() == null || qualification.getExpireTime().isAfter(java.time.LocalDateTime.now())
                ? qualification.getDiscount() : BigDecimal.ONE;
        MemberUserDO member = memberUserMapper.selectById(memberId);
        if (member == null || member.getLevelId() == null) return BigDecimal.ONE;
        MemberLevelDO level = memberLevelMapper.selectById(member.getLevelId());
        return level == null || level.getDiscount() == null ? BigDecimal.ONE : level.getDiscount();
    }
}
