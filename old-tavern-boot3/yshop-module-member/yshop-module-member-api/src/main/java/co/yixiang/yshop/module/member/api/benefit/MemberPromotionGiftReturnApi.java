package co.yixiang.yshop.module.member.api.benefit;

import java.math.BigDecimal;

/** 仅供订单在取消事务中返还已消耗的促销权益，不涉及资金退款。 */
public interface MemberPromotionGiftReturnApi {
    ReturnResult returnForCancellation(Long memberId, Long orderId, BigDecimal amount, Long operatorId);

    record ReturnResult(boolean manualReview, BigDecimal usableAmount, BigDecimal expiredAmount) {}
}
