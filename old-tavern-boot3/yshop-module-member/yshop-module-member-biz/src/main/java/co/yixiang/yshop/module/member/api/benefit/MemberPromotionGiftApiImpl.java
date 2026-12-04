package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.api.benefit.MemberPromotionGiftApi;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftUsageDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftUsageMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/** 按到期时间优先消耗促销权益；不涉及充值余额。 */
@Service
public class MemberPromotionGiftApiImpl implements MemberPromotionGiftApi {
    @Resource private MemberGiftMapper memberGiftMapper;
    @Resource private MemberBenefitLogMapper memberBenefitLogMapper;
    @Resource private MemberUserMapper memberUserMapper;
    @Resource private MemberGiftUsageMapper memberGiftUsageMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BigDecimal consumeForOrder(Long memberId, Long orderId, BigDecimal maxAmount) {
        if (memberId == null || memberId <= 0 || maxAmount == null || maxAmount.signum() <= 0) return BigDecimal.ZERO;
        BigDecimal remaining = maxAmount;
        // 同一会员多桌同时下单时，锁住权益明细后再扣减，避免重复使用。
        for (MemberGiftDO gift : memberGiftMapper.selectActiveForUpdate(memberId)) {
            if (remaining.signum() <= 0) break;
            if (gift.getExpireTime() != null && !gift.getExpireTime().isAfter(java.time.LocalDateTime.now())) continue;
            BigDecimal used = gift.getRemainAmount().min(remaining);
            gift.setRemainAmount(gift.getRemainAmount().subtract(used));
            if (gift.getRemainAmount().signum() == 0) gift.setStatus(1);
            memberGiftMapper.updateById(gift);
            var usage = new MemberGiftUsageDO();
            usage.setMemberId(memberId); usage.setOrderId(orderId); usage.setGiftId(gift.getId());
            usage.setAmount(used); usage.setExpireTime(gift.getExpireTime());
            memberGiftUsageMapper.insert(usage);
            remaining = remaining.subtract(used);
        }
        BigDecimal consumed = maxAmount.subtract(remaining);
        if (consumed.signum() > 0) {
            memberUserMapper.decGiftRemain(memberId, consumed);
            MemberBenefitLogDO log = new MemberBenefitLogDO();
            log.setMemberId(memberId); log.setBenefitType(5); log.setOrderId(orderId);
            log.setValue(consumed.toPlainString()); log.setRemark("堂食订单促销权益抵扣");
            memberBenefitLogMapper.insert(log);
        }
        return consumed;
    }

    @Override
    public void recordBenefitUsage(Long memberId, Long orderId, Long operatorId, Integer benefitType, String value, String remark) {
        if (memberId == null || memberId <= 0) return;
        MemberBenefitLogDO log = new MemberBenefitLogDO();
        log.setMemberId(memberId); log.setOrderId(orderId); log.setOperatorId(operatorId);
        log.setBenefitType(benefitType); log.setValue(value); log.setRemark(remark);
        memberBenefitLogMapper.insert(log);
    }
}
