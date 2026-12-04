package co.yixiang.yshop.module.member.api.benefit;

import java.math.BigDecimal;

/** 抽奖奖励发放；同一抽奖记录只对应一笔促销权益。 */
public interface MemberLotteryGiftApi {
    record Grant(Long giftId, Long logId) {}
    Grant grant(Long lotteryId, Long orderId, Long memberId, BigDecimal amount);
}
