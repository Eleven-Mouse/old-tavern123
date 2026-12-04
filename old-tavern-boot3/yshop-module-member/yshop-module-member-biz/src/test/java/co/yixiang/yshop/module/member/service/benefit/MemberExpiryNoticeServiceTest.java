package co.yixiang.yshop.module.member.service.benefit;

import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.binarywang.wx.miniapp.bean.WxMaSubscribeMessage;
import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberExpiryNoticeDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberExpirySubscriptionDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberExpiryNoticeMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberExpirySubscriptionMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO;
import co.yixiang.yshop.module.system.api.sms.SmsSendApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DuplicateKeyException;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberExpiryNoticeServiceTest {
    @InjectMocks private MemberExpiryNoticeService service;
    @Mock private MemberExpiryNoticeMapper noticeMapper;
    @Mock private MemberExpirySubscriptionMapper subscriptionMapper;
    @Mock private MemberUserMapper memberUserMapper;
    @Mock private MemberExpiryNoticeProperties properties;
    @Mock private MemberOperationService operations;
    @Mock private SmsSendApi smsSendApi;
    @Mock(answer = Answers.RETURNS_DEEP_STUBS) private WxMaService wxMaService;

    @Test
    void context_shouldStartWhenUnrelatedNoticeMapperExists() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean("noticeMapper", Object.class, Object::new);
            context.registerBean("memberExpiryNoticeMapper", MemberExpiryNoticeMapper.class, () -> noticeMapper);
            context.registerBean(MemberExpirySubscriptionMapper.class, () -> subscriptionMapper);
            context.registerBean(MemberUserMapper.class, () -> memberUserMapper);
            context.registerBean(MemberExpiryNoticeProperties.class, () -> properties);
            context.getBeanFactory().registerSingleton("operations", operations);
            context.registerBean(SmsSendApi.class, () -> smsSendApi);
            context.registerBean(WxMaService.class, () -> wxMaService);
            context.getBeanFactory().registerSingleton("giftService", mock(MemberGiftService.class));
            context.getBeanFactory().registerSingleton("couponService", mock(MemberCouponExpiryService.class));
            context.registerBean(WebSocketSenderApi.class, () -> mock(WebSocketSenderApi.class));
            context.register(MemberExpiryNoticeService.class);
            context.refresh();

            assertNotNull(context.getBean(MemberExpiryNoticeService.class));
        }
    }

    private MemberGiftExpiryReminderDTO benefit() {
        return new MemberGiftExpiryReminderDTO(8L, 1L, BigDecimal.TEN, BigDecimal.TEN, "生日礼",
                LocalDateTime.now().plusDays(3), 3);
    }

    private void smsSubscriber() {
        when(subscriptionMapper.findByMemberId(1L)).thenReturn(new MemberExpirySubscriptionDO().setSmsEnabled(true));
        when(memberUserMapper.selectById(1L)).thenReturn(new MemberUserDO().setId(1L).setMobile("13800000000"));
        when(properties.isSmsEnabled()).thenReturn(true);
    }

    @Test
    void notifyMember_shouldSkipCustomerWithoutOptIn() {
        assertEquals(0, service.notifyMember("GIFT", benefit()));
        verifyNoInteractions(smsSendApi, wxMaService, noticeMapper);
    }

    @Test
    void notifyMember_shouldRecordSmsSubmissionReference() {
        smsSubscriber();
        when(properties.getSmsTemplateCode()).thenReturn("expiry-test");
        when(smsSendApi.sendSingleSmsToMember(any())).thenReturn(42L);

        assertEquals(1, service.notifyMember("GIFT", benefit()));

        ArgumentCaptor<MemberExpiryNoticeDO> captor = ArgumentCaptor.forClass(MemberExpiryNoticeDO.class);
        verify(noticeMapper).updateById(captor.capture());
        assertEquals(1, captor.getValue().getStatus());
        assertEquals(42L, captor.getValue().getChannelLogId());
    }

    @Test
    void notifyMember_shouldNotSendDuplicateNotice() {
        smsSubscriber();
        when(noticeMapper.insert(any(MemberExpiryNoticeDO.class))).thenThrow(new DuplicateKeyException("duplicate"));

        assertEquals(0, service.notifyMember("GIFT", benefit()));

        verifyNoInteractions(smsSendApi);
        verify(noticeMapper, never()).updateById(any(MemberExpiryNoticeDO.class));
    }

    @Test
    void notifyMember_shouldRecordFailureWithoutSensitiveErrorText() {
        smsSubscriber();
        when(properties.getSmsTemplateCode()).thenReturn("expiry-test");
        when(smsSendApi.sendSingleSmsToMember(any())).thenThrow(new IllegalStateException("sensitive recipient"));

        assertEquals(0, service.notifyMember("COUPON", benefit()));

        ArgumentCaptor<MemberExpiryNoticeDO> captor = ArgumentCaptor.forClass(MemberExpiryNoticeDO.class);
        verify(noticeMapper).updateById(captor.capture());
        assertEquals(2, captor.getValue().getStatus());
        assertEquals("IllegalStateException", captor.getValue().getErrorCode());
    }

    @Test
    void notifyMember_shouldNotSendWechatIfSingleUsePermissionWasConsumed() {
        when(subscriptionMapper.findByMemberId(1L)).thenReturn(new MemberExpirySubscriptionDO().setWechatReady(true).setWechatTemplateId("T"));
        when(memberUserMapper.selectById(1L)).thenReturn(new MemberUserDO().setId(1L).setRoutineOpenid("test-openid"));
        when(properties.isWechatEnabled()).thenReturn(true);
        when(properties.getWechatTemplateId()).thenReturn("T");

        assertEquals(0, service.notifyMember("GIFT", benefit()));

        verifyNoInteractions(wxMaService);
        ArgumentCaptor<MemberExpiryNoticeDO> captor = ArgumentCaptor.forClass(MemberExpiryNoticeDO.class);
        verify(noticeMapper).updateById(captor.capture());
        assertEquals(3, captor.getValue().getStatus());
    }

    @Test
    void notifyMember_shouldUseMatchingWechatTemplateAndConsumeOnePermission() throws Exception {
        when(subscriptionMapper.findByMemberId(1L)).thenReturn(new MemberExpirySubscriptionDO().setWechatReady(true).setWechatTemplateId("T"));
        when(memberUserMapper.selectById(1L)).thenReturn(new MemberUserDO().setId(1L).setRoutineOpenid("test-openid"));
        when(properties.isWechatEnabled()).thenReturn(true);
        when(properties.getWechatTemplateId()).thenReturn("T");
        when(properties.getWechatNameField()).thenReturn("thing1");
        when(properties.getWechatExpiryField()).thenReturn("time2");
        when(subscriptionMapper.consumeWechat(1L, "T")).thenReturn(1);

        assertEquals(1, service.notifyMember("COUPON", benefit()));

        ArgumentCaptor<WxMaSubscribeMessage> captor = ArgumentCaptor.forClass(WxMaSubscribeMessage.class);
        verify(wxMaService.getMsgService()).sendSubscribeMsg(captor.capture());
        assertEquals("T", captor.getValue().getTemplateId());
        assertEquals("pages/mine/mine", captor.getValue().getPage());
        assertEquals(2, captor.getValue().getData().size());
        verify(subscriptionMapper).consumeWechat(1L, "T");
    }
}
