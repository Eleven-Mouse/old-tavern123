package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberPromotionGiftReturnApiImplTest {
    @InjectMocks private MemberPromotionGiftReturnApiImpl api;
    @Mock private MemberGiftUsageMapper usageMapper;
    @Mock private MemberGiftReturnMapper returnMapper;
    @Mock private MemberGiftMapper giftMapper;
    @Mock private MemberUserMapper memberUserMapper;
    @Mock private MemberBenefitLogMapper logMapper;
    private final LocalDateTime future = LocalDateTime.now().plusDays(3).withNano(0);
    private final LocalDateTime past = LocalDateTime.now().minusDays(1).withNano(0);

    @Test
    void cancellation_shouldRestoreOriginalSourcesWithoutExtendingExpiredGift() {
        var first = gift(3L, future);
        var second = gift(4L, past);
        when(usageMapper.selectForOrder(1L, 2L)).thenReturn(List.of(usage(3L, "3.00", future), usage(4L, "2.00", past)));
        when(giftMapper.selectForReturn(1L, List.of(3L, 4L))).thenReturn(List.of(first, second));
        when(giftMapper.updateById(any(MemberGiftDO.class))).thenReturn(1);
        when(memberUserMapper.incGiftRemain(1L, new BigDecimal("3.00"))).thenReturn(1);

        var result = api.returnForCancellation(1L, 2L, new BigDecimal("5.00"), 9L);

        assertFalse(result.manualReview());
        assertEquals(new BigDecimal("3.00"), result.usableAmount());
        assertEquals(new BigDecimal("2.00"), result.expiredAmount());
        assertEquals(0, first.getStatus()); assertEquals(2, second.getStatus());
        assertEquals(future, first.getExpireTime()); assertEquals(past, second.getExpireTime());
        assertEquals(new BigDecimal("3.00"), first.getRemainAmount());
        assertEquals(new BigDecimal("2.00"), second.getRemainAmount());
        verify(logMapper).insert(argThat((MemberBenefitLogDO log) -> log.getBenefitType() == 6 && log.getOrderId() == 2L));
    }

    @Test
    void cancellationRestoresPermanentGift() {
        var source = gift(3L, null);
        when(usageMapper.selectForOrder(1L, 2L)).thenReturn(List.of(usage(3L, "3.00", null)));
        when(giftMapper.selectForReturn(1L, List.of(3L))).thenReturn(List.of(source));
        when(giftMapper.updateById(any(MemberGiftDO.class))).thenReturn(1);
        when(memberUserMapper.incGiftRemain(1L, new BigDecimal("3.00"))).thenReturn(1);
        var result = api.returnForCancellation(1L, 2L, new BigDecimal("3.00"), 9L);
        assertFalse(result.manualReview());
        assertEquals(new BigDecimal("3.00"), result.usableAmount());
        assertNull(source.getExpireTime());
    }

    @Test
    void legacyOrderWithoutUsage_shouldCreateManualRecordWithoutRestoring() {
        when(usageMapper.selectForOrder(1L, 2L)).thenReturn(List.of());
        assertTrue(api.returnForCancellation(1L, 2L, BigDecimal.TEN, 9L).manualReview());
        verify(returnMapper).updateById(argThat((MemberGiftReturnDO row) -> row.getStatus() == 2));
        verify(logMapper).insert(argThat((MemberBenefitLogDO log) -> log.getBenefitType() == 7));
        verifyNoInteractions(giftMapper, memberUserMapper);
    }

    @Test
    void incompleteAllocation_shouldNotPartiallyRestore() {
        when(usageMapper.selectForOrder(1L, 2L)).thenReturn(List.of(usage(3L, "3.00", future)));
        assertTrue(api.returnForCancellation(1L, 2L, BigDecimal.TEN, 9L).manualReview());
        verifyNoInteractions(giftMapper, memberUserMapper);
    }

    @Test
    void changedSourceExpiry_shouldRequireManualReviewWithoutAnyUpdate() {
        when(usageMapper.selectForOrder(1L, 2L)).thenReturn(List.of(usage(3L, "3.00", future), usage(4L, "2.00", past)));
        when(giftMapper.selectForReturn(1L, List.of(3L, 4L))).thenReturn(List.of(gift(3L, future), gift(4L, future)));
        assertTrue(api.returnForCancellation(1L, 2L, new BigDecimal("5.00"), 9L).manualReview());
        verify(giftMapper, never()).updateById(any(MemberGiftDO.class));
        verifyNoInteractions(memberUserMapper);
    }

    @Test
    void duplicateReturn_shouldOnlyReadPreviousResult() {
        var previous = new MemberGiftReturnDO();
        previous.setMemberId(1L); previous.setAmount(BigDecimal.TEN); previous.setStatus(1);
        previous.setUsableAmount(BigDecimal.TEN); previous.setExpiredAmount(BigDecimal.ZERO);
        when(returnMapper.insert(any(MemberGiftReturnDO.class))).thenThrow(new DuplicateKeyException("duplicate"));
        when(returnMapper.selectOne(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class), eq(2L))).thenReturn(previous);
        assertEquals(BigDecimal.TEN, api.returnForCancellation(1L, 2L, BigDecimal.TEN, 9L).usableAmount());
        verifyNoInteractions(usageMapper, giftMapper, memberUserMapper, logMapper);
    }

    @Test
    void failedMemberAggregate_shouldThrowToRollbackCancellation() {
        when(usageMapper.selectForOrder(1L, 2L)).thenReturn(List.of(usage(3L, "3.00", future)));
        when(giftMapper.selectForReturn(1L, List.of(3L))).thenReturn(List.of(gift(3L, future)));
        when(giftMapper.updateById(any(MemberGiftDO.class))).thenReturn(1);
        assertThrows(IllegalStateException.class, () -> api.returnForCancellation(1L, 2L, new BigDecimal("3.00"), 9L));
        verifyNoInteractions(logMapper);
    }

    private MemberGiftDO gift(Long id, LocalDateTime expiry) {
        var gift = new MemberGiftDO();
        gift.setId(id); gift.setMemberId(1L); gift.setAmount(BigDecimal.TEN); gift.setRemainAmount(BigDecimal.ZERO);
        gift.setStatus(1); gift.setExpireTime(expiry);
        return gift;
    }

    private MemberGiftUsageDO usage(Long id, String amount, LocalDateTime expiry) {
        var usage = new MemberGiftUsageDO();
        usage.setGiftId(id); usage.setAmount(new BigDecimal(amount)); usage.setExpireTime(expiry);
        return usage;
    }
}
