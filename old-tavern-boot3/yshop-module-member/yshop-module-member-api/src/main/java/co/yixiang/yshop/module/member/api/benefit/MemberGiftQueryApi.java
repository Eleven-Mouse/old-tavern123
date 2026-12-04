package co.yixiang.yshop.module.member.api.benefit;

import java.math.BigDecimal;

public interface MemberGiftQueryApi {
    BigDecimal availableAmount(Long memberId);
}
