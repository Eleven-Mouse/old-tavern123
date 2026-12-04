package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftReturnDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftUsageDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftReturnMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftUsageMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 只还原有完整分摊的原始权益；不能确认来源时保留人工核对记录。 */
@Service
public class MemberPromotionGiftReturnApiImpl implements MemberPromotionGiftReturnApi {
    @Resource private MemberGiftUsageMapper usageMapper;
    @Resource private MemberGiftReturnMapper returnMapper;
    @Resource private MemberGiftMapper giftMapper;
    @Resource private MemberUserMapper memberUserMapper;
    @Resource private MemberBenefitLogMapper logMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReturnResult returnForCancellation(Long memberId, Long orderId, BigDecimal amount, Long operatorId) {
        if (memberId == null || memberId <= 0 || orderId == null || amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("返还必须关联有效会员、订单及正数促销抵扣额");
        }
        MemberGiftReturnDO record = new MemberGiftReturnDO();
        record.setMemberId(memberId); record.setOrderId(orderId); record.setAmount(amount);
        record.setUsableAmount(BigDecimal.ZERO); record.setExpiredAmount(BigDecimal.ZERO);
        record.setStatus(0); record.setOperatorId(operatorId);
        try {
            returnMapper.insert(record);
        } catch (DuplicateKeyException ex) {
            var previous = returnMapper.selectOne(MemberGiftReturnDO::getOrderId, orderId);
            if (previous == null || !memberId.equals(previous.getMemberId()) || amount.compareTo(previous.getAmount()) != 0
                    || previous.getStatus() == 0) throw new IllegalStateException("返还记录不一致，禁止重复处理");
            return new ReturnResult(previous.getStatus() == 2, previous.getUsableAmount(), previous.getExpiredAmount());
        }
        var usages = usageMapper.selectForOrder(memberId, orderId);
        if (usages.isEmpty() || usages.stream().anyMatch(usage -> usage.getAmount() == null || usage.getAmount().signum() <= 0)
                || usages.stream().map(MemberGiftUsageDO::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(amount) != 0
                || usages.stream().map(MemberGiftUsageDO::getGiftId).distinct().count() != usages.size()) {
            return manualReview(record, "缺少完整原始扣减分摊");
        }
        var gifts = giftMapper.selectForReturn(memberId, usages.stream().map(MemberGiftUsageDO::getGiftId).toList());
        var byId = gifts.stream().collect(Collectors.toMap(MemberGiftDO::getId, Function.identity()));
        // 全部校验通过后再写入，避免部分返还后又进入人工核对。
        for (var usage : usages) {
            var gift = byId.get(usage.getGiftId());
            if (gift == null || !memberId.equals(gift.getMemberId())
                    || !Objects.equals(gift.getExpireTime(), usage.getExpireTime()) || gift.getRemainAmount() == null
                    || gift.getAmount() == null || gift.getRemainAmount().add(usage.getAmount()).compareTo(gift.getAmount()) > 0) {
                return manualReview(record, "原始权益来源、期限或额度不一致");
            }
        }
        LocalDateTime now = LocalDateTime.now();
        BigDecimal expiredRemainder = BigDecimal.ZERO;
        for (var usage : usages) {
            var gift = byId.get(usage.getGiftId());
            boolean usable = gift.getExpireTime() == null || gift.getExpireTime().isAfter(now);
            if (!usable && Integer.valueOf(0).equals(gift.getStatus())) expiredRemainder = expiredRemainder.add(gift.getRemainAmount());
            gift.setRemainAmount(gift.getRemainAmount().add(usage.getAmount()));
            gift.setStatus(usable ? 0 : 2);
            if (giftMapper.updateById(gift) != 1) throw new IllegalStateException("原始权益返还失败");
            if (usable) record.setUsableAmount(record.getUsableAmount().add(usage.getAmount()));
            else record.setExpiredAmount(record.getExpiredAmount().add(usage.getAmount()));
        }
        if (expiredRemainder.signum() > 0 && memberUserMapper.decGiftRemain(memberId, expiredRemainder) != 1) {
            throw new IllegalStateException("过期权益汇总更新失败");
        }
        if (record.getUsableAmount().signum() > 0 && memberUserMapper.incGiftRemain(memberId, record.getUsableAmount()) != 1) {
            throw new IllegalStateException("会员权益汇总返还失败");
        }
        record.setStatus(1); record.setReason("按原来源与原期限返还");
        returnMapper.updateById(record);
        log(record, 6, "取消返还；可用=" + record.getUsableAmount() + "，已过期=" + record.getExpiredAmount());
        return new ReturnResult(false, record.getUsableAmount(), record.getExpiredAmount());
    }

    private ReturnResult manualReview(MemberGiftReturnDO record, String reason) {
        record.setStatus(2); record.setReason(reason);
        returnMapper.updateById(record);
        log(record, 7, "取消订单权益待人工核对：" + reason);
        return new ReturnResult(true, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    private void log(MemberGiftReturnDO record, int type, String remark) {
        var log = new MemberBenefitLogDO();
        log.setMemberId(record.getMemberId()); log.setOrderId(record.getOrderId()); log.setOperatorId(record.getOperatorId());
        log.setBenefitType(type); log.setValue(record.getAmount().toPlainString()); log.setRemark(remark);
        logMapper.insert(log);
    }
}
