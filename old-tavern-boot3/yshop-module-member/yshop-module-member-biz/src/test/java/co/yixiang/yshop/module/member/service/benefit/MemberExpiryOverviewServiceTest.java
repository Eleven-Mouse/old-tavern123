package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.coupon.api.expiry.CouponExpiryApi;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.operation.MemberDrinkGrantMapper;
import co.yixiang.yshop.module.member.dal.mysql.operation.MemberQualificationMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberExpiryOverviewServiceTest {
    @InjectMocks private MemberExpiryOverviewService service;
    @Mock private MemberUserMapper users;
    @Mock private MemberGiftMapper gifts;
    @Mock private MemberDrinkGrantMapper drinks;
    @Mock private MemberQualificationMapper qualifications;
    @Mock private CouponExpiryApi coupons;
    @Mock private MemberPointService points;

    @Test
    void returnsAllFutureBenefitsSortedAcrossTypesForCurrentMember() {
        var now = LocalDateTime.now();
        var member = MemberUserDO.builder().id(7L).integral(new BigDecimal("120")).build();
        when(users.selectById(7L)).thenReturn(member);
        var lot = new co.yixiang.yshop.module.member.dal.dataobject.operation.MemberPointLogDO();
        lot.setId(8L); lot.setRemaining(120L); lot.setExpireTime(now.plusDays(12)); lot.setReason("积分礼遇");
        when(points.overview(member)).thenReturn(new MemberPointService.PointOverview(120, 30, List.of(lot)));
        when(gifts.selectActiveByMemberId(7L)).thenReturn(List.of(
                new MemberGiftDO().setId(2L).setRemainAmount(new BigDecimal("30")).setExpireTime(now.plusDays(30)),
                new MemberGiftDO().setId(1L).setRemainAmount(new BigDecimal("20")).setExpireTime(now.plusDays(10))));
        when(drinks.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of());
        when(coupons.findExpiring(any(), any(), eq(7L))).thenReturn(List.of(
                new CouponExpiryApi.ExpiringCoupon(3L, 7L, "优惠券", BigDecimal.TEN, now.plusDays(15)),
                new CouponExpiryApi.ExpiringCoupon(4L, 7L, "过期券", BigDecimal.TEN, now.minusDays(1))));
        var result = service.get(7L);
        assertEquals(120, result.points());
        assertEquals(30, result.pendingPoints());
        assertEquals(List.of("gift-1", "points-8", "coupon-3", "gift-2"), result.items().stream().map(MemberExpiryOverviewService.Item::key).toList());
        assertEquals(new BigDecimal("20"), result.items().get(0).value());
        verify(gifts).selectActiveByMemberId(7L);
        verify(coupons).findExpiring(any(), any(), eq(7L));
    }

    @Test
    void missingMemberDoesNotReadBenefits() {
        assertThrows(RuntimeException.class, () -> service.get(9L));
        verifyNoInteractions(gifts, drinks, qualifications, coupons, points);
    }
}
