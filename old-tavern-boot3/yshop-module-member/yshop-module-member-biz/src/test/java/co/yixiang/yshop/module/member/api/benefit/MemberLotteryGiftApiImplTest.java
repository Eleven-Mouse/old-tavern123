package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MemberLotteryGiftApiImplTest {
    private final MemberGiftMapper gifts = mock(MemberGiftMapper.class);
    private final MemberBenefitLogMapper logs = mock(MemberBenefitLogMapper.class);
    private final MemberUserMapper users = mock(MemberUserMapper.class);
    private final MemberLotteryGiftApiImpl service = new MemberLotteryGiftApiImpl(gifts, logs, users);

    @Test void createsPermanentGiftAndAudit() {
        when(gifts.insert(any(MemberGiftDO.class))).thenAnswer(call -> { call.<MemberGiftDO>getArgument(0).setId(7L); return 1; });
        when(logs.insert(any(MemberBenefitLogDO.class))).thenAnswer(call -> { call.<MemberBenefitLogDO>getArgument(0).setId(8L); return 1; });
        when(users.incGiftRemain(3L, new BigDecimal("8.88"))).thenReturn(1);
        assertEquals(new MemberLotteryGiftApi.Grant(7L, 8L), service.grant(1L, 2L, 3L, new BigDecimal("8.88")));
        verify(gifts).insert(argThat((MemberGiftDO g) -> g.getExpireTime() == null && "lottery_1".equals(g.getRequestId())));
        verify(logs).insert(argThat((MemberBenefitLogDO l) -> l.getOrderId() == 2L && "lottery_1".equals(l.getRemark())));
    }

    @Test void failedBalanceUpdateStopsBeforeAuditAndMustRollback() throws Exception {
        when(gifts.insert(any(MemberGiftDO.class))).thenAnswer(call -> { call.<MemberGiftDO>getArgument(0).setId(7L); return 1; });
        assertThrows(IllegalStateException.class, () -> service.grant(1L, 2L, 3L, new BigDecimal("8.88")));
        verifyNoInteractions(logs);
        var tx = MemberLotteryGiftApiImpl.class.getMethod("grant", Long.class, Long.class, Long.class, BigDecimal.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertEquals(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, tx.propagation());
        assertTrue(java.util.Arrays.asList(tx.rollbackFor()).contains(Exception.class));
    }

    @Test void replayReturnsOriginalWithoutIncreasingBalance() {
        when(gifts.insert(any(MemberGiftDO.class))).thenThrow(new DuplicateKeyException("duplicate"));
        var previous = new MemberGiftDO(); previous.setId(7L); previous.setMemberId(3L); previous.setSource(5); previous.setAmount(new BigDecimal("8.88"));
        when(gifts.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(previous);
        var log = new MemberBenefitLogDO(); log.setId(8L); log.setMemberId(3L);
        when(logs.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(log);
        assertEquals(new MemberLotteryGiftApi.Grant(7L, 8L), service.grant(1L, 2L, 3L, new BigDecimal("8.88")));
        verifyNoInteractions(users);
        verify(logs, never()).insert(any(MemberBenefitLogDO.class));
    }
}
