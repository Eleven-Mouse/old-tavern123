package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberGiftCreateReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberTagMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyInt;

@ExtendWith(MockitoExtension.class)
class MemberGiftServiceImplTest {

    @InjectMocks private MemberGiftServiceImpl service;
    @Mock private MemberGiftMapper memberGiftMapper;
    @Mock private MemberTagMapper memberTagMapper;
    @Mock private MemberUserMapper memberUserMapper;
    @Mock private WebSocketSenderApi webSocketSenderApi;

    @Test
    void createGift_shouldRecordNonStoredValueAndIncreaseAvailableAmount() {
        MemberGiftCreateReqVO request = new MemberGiftCreateReqVO();
        request.setMemberId(1L);
        request.setSource(1);
        request.setAmount(new BigDecimal("38.80"));
        request.setReason("活动赠送");
        request.setExpireTime(LocalDateTime.now().plusDays(30));
        when(memberUserMapper.selectById(1L)).thenReturn(new MemberUserDO().setId(1L));
        doAnswer(invocation -> { invocation.getArgument(0, MemberGiftDO.class).setId(9L); return 1; })
                .when(memberGiftMapper).insert(any(MemberGiftDO.class));

        when(memberUserMapper.incGiftRemain(1L, request.getAmount())).thenReturn(1);
        assertEquals(9L, service.createGift(request));

        ArgumentCaptor<MemberGiftDO> gift = ArgumentCaptor.forClass(MemberGiftDO.class);
        verify(memberGiftMapper).insert(gift.capture());
        assertEquals(new BigDecimal("38.80"), gift.getValue().getRemainAmount());
        assertEquals(0, gift.getValue().getStatus());
        verify(memberUserMapper).incGiftRemain(1L, new BigDecimal("38.80"));
    }

    @Test
    void expireDueGifts_shouldUpdateStatusAndAggregateInOneTransaction() {
        var gift = new MemberGiftDO().setId(9L).setMemberId(1L).setRemainAmount(new BigDecimal("12.00")).setStatus(0);
        when(memberGiftMapper.selectList(any())).thenReturn(List.of(gift));
        when(memberGiftMapper.updateById(gift)).thenReturn(1);
        when(memberUserMapper.decGiftRemain(1L, gift.getRemainAmount())).thenReturn(1);
        assertEquals(1, service.expireDueGifts());
        assertEquals(2, gift.getStatus());
        verify(memberUserMapper).decGiftRemain(1L, new BigDecimal("12.00"));
    }

    @Test
    void sameGrantRequestReturnsOriginalGiftWithoutIncreasingAmountAgain() {
        var request = new MemberGiftCreateReqVO(); request.setRequestId("grant-request-1"); request.setMemberId(1L);
        request.setSource(2); request.setAmount(new BigDecimal("10.00")); request.setReason("老板赠送");
        request.setExpireTime(LocalDateTime.now().plusDays(10).withNano(0));
        var gift = new MemberGiftDO().setId(9L).setMemberId(1L).setAmount(new BigDecimal("10.00"))
                .setSource(2).setReason(request.getReason()).setExpireTime(request.getExpireTime());
        when(memberUserMapper.selectById(1L)).thenReturn(new MemberUserDO().setId(1L));
        when(memberGiftMapper.selectOne(any())).thenReturn(gift);
        org.mockito.Mockito.doThrow(new org.springframework.dao.DuplicateKeyException("duplicate request")).when(memberGiftMapper).insert(any(MemberGiftDO.class));
        assertEquals(9L, service.createGift(request));
        verify(memberUserMapper, org.mockito.Mockito.never()).incGiftRemain(any(), any());
        request.setAmount(new BigDecimal("20.00"));
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> service.createGift(request));
    }

    @Test
    void markExpiringGifts_shouldPushTodayAfterClaimingReminder() {
        MemberGiftDO gift = new MemberGiftDO().setId(9L).setMemberId(1L)
                .setRemainAmount(new BigDecimal("10.00")).setExpireTime(LocalDateTime.now().plusHours(1));
        when(memberGiftMapper.selectExpiryReminders(any(), any())).thenReturn(List.of(gift));
        when(memberGiftMapper.advanceReminder(eq(9L), anyInt(), any()))
                .thenAnswer(call -> Integer.valueOf(4).equals(call.getArgument(1)) ? 1 : 0);

        assertEquals(1, service.markExpiringGifts());

        verify(webSocketSenderApi).sendObject(eq(2), eq("gift-expire"), eq(Map.of(
                "memberId", 1L, "amount", gift.getRemainAmount(), "expireTime", gift.getExpireTime(), "days", 0)));
    }

    @Test
    void markExpiringGifts_shouldNotPushIfAnotherRunAlreadyClaimedReminder() {
        when(memberGiftMapper.selectExpiryReminders(any(), any())).thenReturn(List.of(new MemberGiftDO().setId(9L)));

        assertEquals(0, service.markExpiringGifts());

        verifyNoInteractions(webSocketSenderApi);
    }

    @Test
    void getExpiryReminders_shouldUseNowUntilTomorrowForToday() {
        LocalDateTime before = LocalDateTime.now();
        MemberGiftDO gift = new MemberGiftDO().setId(9L).setMemberId(1L).setRemainAmount(BigDecimal.TEN)
                .setExpireTime(before.toLocalDate().atTime(23, 59, 59));
        when(memberGiftMapper.selectExpiryReminders(any(), any())).thenReturn(List.of(gift));

        var result = service.getExpiryReminders(0);

        ArgumentCaptor<LocalDateTime> start = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> end = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(memberGiftMapper).selectExpiryReminders(start.capture(), end.capture());
        assertFalse(start.getValue().isBefore(before));
        assertEquals(start.getValue().toLocalDate().plusDays(1).atStartOfDay(), end.getValue());
        assertEquals(0, result.get(0).days());
    }

    @Test
    void getExpiryReminders_shouldIncludeSeventhCalendarDayInDefaultSnapshot() {
        when(memberGiftMapper.selectExpiryReminders(any(), any())).thenReturn(List.of());

        service.getExpiryReminders(null);

        ArgumentCaptor<LocalDateTime> start = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> end = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(memberGiftMapper).selectExpiryReminders(start.capture(), end.capture());
        assertEquals(start.getValue().toLocalDate().plusDays(8).atStartOfDay(), end.getValue());
    }
}
