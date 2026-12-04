package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.coupon.api.expiry.CouponExpiryApi;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Validated
public class MemberCouponExpiryService {
    @Resource private CouponExpiryApi couponExpiryApi;

    public List<MemberGiftExpiryReminderDTO> getReminders(@Min(0) @Max(7) Integer days, Long memberId) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = days == null || days == 0 ? now : now.toLocalDate().plusDays(days).atStartOfDay();
        LocalDateTime end = now.toLocalDate().plusDays(days == null ? 8 : days + 1).atStartOfDay();
        return couponExpiryApi.findExpiring(start, end, memberId).stream().map(coupon -> new MemberGiftExpiryReminderDTO(
                coupon.id(), coupon.memberId(), coupon.value(), coupon.value(), coupon.title(), coupon.expireTime(),
                ChronoUnit.DAYS.between(now.toLocalDate(), coupon.expireTime().toLocalDate()))).toList();
    }
}
