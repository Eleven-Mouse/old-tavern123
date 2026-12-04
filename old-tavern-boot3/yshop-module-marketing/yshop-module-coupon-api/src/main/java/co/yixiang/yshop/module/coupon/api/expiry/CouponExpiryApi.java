package co.yixiang.yshop.module.coupon.api.expiry;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 会员已领取优惠券的只读到期投影，不涉及第三方平台券核销。 */
public interface CouponExpiryApi {
    List<ExpiringCoupon> findExpiring(LocalDateTime start, LocalDateTime end, Long memberId);

    record ExpiringCoupon(Long id, Long memberId, String title, BigDecimal value, LocalDateTime expireTime) {}
}
