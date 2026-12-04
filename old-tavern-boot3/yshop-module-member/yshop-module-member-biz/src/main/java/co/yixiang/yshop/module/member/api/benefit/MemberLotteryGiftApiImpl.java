package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class MemberLotteryGiftApiImpl implements MemberLotteryGiftApi {
    private final MemberGiftMapper gifts;
    private final MemberBenefitLogMapper logs;
    private final MemberUserMapper users;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public Grant grant(Long lotteryId, Long orderId, Long memberId, BigDecimal amount) {
        if (lotteryId == null || orderId == null || memberId == null || memberId <= 0 || amount == null || amount.signum() <= 0)
            throw new IllegalArgumentException("抽奖权益来源或金额无效");
        String requestId = "lottery_" + lotteryId;
        MemberGiftDO gift = new MemberGiftDO();
        gift.setRequestId(requestId); gift.setMemberId(memberId); gift.setAmount(amount); gift.setRemainAmount(amount);
        gift.setSource(5); gift.setReason("消费抽奖奖励"); gift.setStatus(0); gift.setReminded(0);
        try {
            if (gifts.insert(gift) != 1 || gift.getId() == null) throw new IllegalStateException("抽奖权益保存失败");
        } catch (DuplicateKeyException duplicate) {
            var previous = gifts.selectOne(new LambdaQueryWrapper<MemberGiftDO>()
                    .eq(MemberGiftDO::getRequestId, requestId).last("FOR UPDATE"));
            if (previous == null || !Objects.equals(previous.getMemberId(), memberId)
                    || previous.getAmount().compareTo(amount) != 0 || !Integer.valueOf(5).equals(previous.getSource()))
                throw new IllegalStateException("抽奖权益来源不一致", duplicate);
            var log = logs.selectOne(new LambdaQueryWrapper<MemberBenefitLogDO>().eq(MemberBenefitLogDO::getOrderId, orderId)
                    .eq(MemberBenefitLogDO::getBenefitType, 8).eq(MemberBenefitLogDO::getRemark, requestId));
            if (log == null || !Objects.equals(log.getMemberId(), memberId)) throw new IllegalStateException("抽奖权益日志缺失");
            return new Grant(previous.getId(), log.getId());
        }
        if (users.incGiftRemain(memberId, amount) != 1) throw new IllegalStateException("会员权益汇总更新失败");
        var log = new MemberBenefitLogDO();
        log.setMemberId(memberId); log.setOrderId(orderId); log.setBenefitType(8);
        log.setValue(amount.toPlainString()); log.setRemark(requestId);
        if (logs.insert(log) != 1) throw new IllegalStateException("抽奖权益日志保存失败");
        return new Grant(gift.getId(), log.getId());
    }
}
