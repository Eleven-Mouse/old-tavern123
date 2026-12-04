package co.yixiang.yshop.module.member.api.benefit;

import java.math.BigDecimal;

/** 为订单提供会员等级折扣；返回 1 表示不打折。 */
public interface MemberLevelBenefitApi {
    BigDecimal getDiscount(Long memberId);
}
