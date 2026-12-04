package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftUsageMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MemberPromotionGiftSafetyTest {
    @Test
    void consume_shouldLockAvailableGiftsAndKeepDeductionAndAuditEqual() {
        MemberGiftMapper gifts = mock(MemberGiftMapper.class);
        MemberBenefitLogMapper logs = mock(MemberBenefitLogMapper.class);
        MemberUserMapper users = mock(MemberUserMapper.class);
        MemberPromotionGiftApiImpl service = new MemberPromotionGiftApiImpl();
        ReflectionTestUtils.setField(service, "memberGiftMapper", gifts);
        ReflectionTestUtils.setField(service, "memberBenefitLogMapper", logs);
        ReflectionTestUtils.setField(service, "memberUserMapper", users);
        ReflectionTestUtils.setField(service, "memberGiftUsageMapper", mock(MemberGiftUsageMapper.class));
        MemberGiftDO first = new MemberGiftDO(); first.setId(1L); first.setRemainAmount(new BigDecimal("15.00"));
        MemberGiftDO second = new MemberGiftDO(); second.setId(2L); second.setRemainAmount(new BigDecimal("25.00"));
        first.setExpireTime(java.time.LocalDateTime.now().plusDays(1)); second.setExpireTime(first.getExpireTime());
        when(gifts.selectActiveForUpdate(7L)).thenReturn(List.of(first, second));
        assertEquals(new BigDecimal("30.00"), service.consumeForOrder(7L, 11L, new BigDecimal("30.00")));
        assertEquals(BigDecimal.ZERO.setScale(2), first.getRemainAmount()); assertEquals(1, first.getStatus());
        assertEquals(new BigDecimal("10.00"), second.getRemainAmount());
        verify(users).decGiftRemain(7L, new BigDecimal("30.00"));
        verify(logs).insert(argThat((MemberBenefitLogDO log) -> log.getMemberId().equals(7L)
                && log.getOrderId().equals(11L) && log.getValue().equals("30.00")));
        verify(gifts, never()).selectActiveByMemberId(anyLong());
        assertEquals(BigDecimal.ZERO, service.consumeForOrder(0L, 12L, BigDecimal.TEN));
    }
}
