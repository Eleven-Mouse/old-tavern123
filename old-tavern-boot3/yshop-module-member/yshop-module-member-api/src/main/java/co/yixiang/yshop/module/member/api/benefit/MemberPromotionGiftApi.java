package co.yixiang.yshop.module.member.api.benefit;

import java.math.BigDecimal;

/** 非储值促销权益的跨模块入口。 */
public interface MemberPromotionGiftApi {
    BigDecimal consumeForOrder(Long memberId, Long orderId, BigDecimal maxAmount);

    void recordBenefitUsage(Long memberId, Long orderId, Long operatorId, Integer benefitType, String value, String remark);
}
