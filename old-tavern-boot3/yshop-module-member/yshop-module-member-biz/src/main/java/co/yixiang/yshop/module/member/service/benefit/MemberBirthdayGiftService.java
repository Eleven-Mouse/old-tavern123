package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitConfigDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitConfigMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 将已启用的生日礼规则发放为可到期的促销权益额度。 */
@Service
public class MemberBirthdayGiftService {
    private static final int BIRTHDAY_GIFT_SOURCE = 4;

    @Resource private MemberBenefitConfigMapper memberBenefitConfigMapper;
    @Resource private MemberGiftMapper memberGiftMapper;
    @Resource private MemberBenefitLogMapper memberBenefitLogMapper;
    @Resource private MemberUserMapper memberUserMapper;

    @Transactional(rollbackFor = Exception.class)
    public int grantToday() {
        LocalDate today = LocalDate.now();
        int granted = 0;
        for (MemberBenefitConfigDO config : memberBenefitConfigMapper.selectList()) {
            if (!isEnabledBirthdayGift(config)) continue;
            for (var member : memberUserMapper.selectBirthdayMembers(today)) {
                if (memberGiftMapper.selectAutoGift(member.getId(), config.getId(), today) != null) continue;
                MemberGiftDO gift = new MemberGiftDO();
                gift.setMemberId(member.getId()); gift.setSource(BIRTHDAY_GIFT_SOURCE);
                gift.setBenefitConfigId(config.getId()); gift.setGrantDate(today);
                gift.setAmount(config.getBirthdayGiftAmount()); gift.setRemainAmount(config.getBirthdayGiftAmount());
                gift.setReason("生日礼：" + config.getName());
                gift.setExpireTime(LocalDateTime.now().plusDays(config.getBirthdayValidDays()));
                gift.setStatus(0); gift.setReminded(0);
                memberGiftMapper.insert(gift);
                memberUserMapper.incGiftRemain(member.getId(), config.getBirthdayGiftAmount());
                MemberBenefitLogDO log = new MemberBenefitLogDO();
                log.setMemberId(member.getId()); log.setBenefitType(3);
                log.setValue(config.getBirthdayGiftAmount().toPlainString());
                log.setRemark("生日礼发放：" + config.getName() + "，权益记录 ID=" + gift.getId());
                memberBenefitLogMapper.insert(log);
                granted++;
            }
        }
        return granted;
    }

    private boolean isEnabledBirthdayGift(MemberBenefitConfigDO config) {
        return Integer.valueOf(3).equals(config.getBenefitType()) && Integer.valueOf(1).equals(config.getStatus())
                && config.getBirthdayGiftAmount() != null && config.getBirthdayGiftAmount().signum() > 0
                && config.getBirthdayValidDays() != null && config.getBirthdayValidDays() > 0;
    }
}
