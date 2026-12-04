package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftUsageDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftUsageMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberPromotionGiftApiImplTest {
    @InjectMocks private MemberPromotionGiftApiImpl api;
    @Mock private MemberGiftMapper memberGiftMapper;
    @Mock private MemberBenefitLogMapper memberBenefitLogMapper;
    @Mock private MemberUserMapper memberUserMapper;
    @Mock private MemberGiftUsageMapper memberGiftUsageMapper;

    @Test
    void anonymousOrNonPositiveAmount_shouldNotConsume() {
        assertEquals(BigDecimal.ZERO, api.consumeForOrder(0L, 2L, BigDecimal.TEN));
        assertEquals(BigDecimal.ZERO, api.consumeForOrder(1L, 2L, BigDecimal.ZERO));
        assertEquals(BigDecimal.ZERO, api.consumeForOrder(1L, 2L, null));
        assertEquals(BigDecimal.ZERO, api.consumeForOrder(1L, 2L, BigDecimal.ONE.negate()));
        verifyNoInteractions(memberGiftMapper, memberBenefitLogMapper, memberUserMapper);
    }

    @Test
    void availableGifts_shouldConsumeInLockedQueryOrderUpToPayable() {
        MemberGiftDO first = gift(3L, "8.00");
        MemberGiftDO second = gift(4L, "20.00");
        MemberGiftDO third = gift(5L, "10.00");
        when(memberGiftMapper.selectActiveForUpdate(1L)).thenReturn(List.of(first, second, third));

        assertEquals(new BigDecimal("12.00"), api.consumeForOrder(1L, 2L, new BigDecimal("12.00")));

        assertEquals(new BigDecimal("0.00"), first.getRemainAmount());
        assertEquals(1, first.getStatus());
        assertEquals(new BigDecimal("16.00"), second.getRemainAmount());
        assertEquals(0, second.getStatus());
        verify(memberGiftMapper, never()).updateById(third);
        verify(memberUserMapper).decGiftRemain(1L, new BigDecimal("12.00"));
        ArgumentCaptor<MemberBenefitLogDO> log = ArgumentCaptor.forClass(MemberBenefitLogDO.class);
        verify(memberBenefitLogMapper).insert(log.capture());
        assertEquals(1L, log.getValue().getMemberId());
        assertEquals(2L, log.getValue().getOrderId());
        assertEquals(5, log.getValue().getBenefitType());
        assertEquals("12.00", log.getValue().getValue());
        var usages = ArgumentCaptor.forClass(MemberGiftUsageDO.class);
        verify(memberGiftUsageMapper, times(2)).insert(usages.capture());
        assertEquals(List.of(3L, 4L), usages.getAllValues().stream().map(usage -> usage.getGiftId()).toList());
        assertEquals(List.of(new BigDecimal("8.00"), new BigDecimal("4.00")), usages.getAllValues().stream().map(usage -> usage.getAmount()).toList());
    }

    @Test
    void insufficientGifts_shouldOnlyDeductActualAvailableAmount() {
        when(memberGiftMapper.selectActiveForUpdate(1L)).thenReturn(List.of(gift(3L, "3.00")));
        assertEquals(new BigDecimal("3.00"), api.consumeForOrder(1L, 2L, new BigDecimal("12.00")));
        verify(memberUserMapper).decGiftRemain(1L, new BigDecimal("3.00"));
    }

    @Test
    void noActiveGifts_shouldNotWriteUsageOrMemberAggregate() {
        when(memberGiftMapper.selectActiveForUpdate(1L)).thenReturn(List.of());
        assertEquals(new BigDecimal("0.00"), api.consumeForOrder(1L, 2L, new BigDecimal("12.00")));
        verifyNoInteractions(memberBenefitLogMapper, memberUserMapper);
    }

    private MemberGiftDO gift(Long id, String amount) {
        MemberGiftDO gift = new MemberGiftDO();
        gift.setId(id);
        gift.setRemainAmount(new BigDecimal(amount));
        gift.setStatus(0);
        gift.setExpireTime(java.time.LocalDateTime.now().plusDays(1));
        return gift;
    }
}
