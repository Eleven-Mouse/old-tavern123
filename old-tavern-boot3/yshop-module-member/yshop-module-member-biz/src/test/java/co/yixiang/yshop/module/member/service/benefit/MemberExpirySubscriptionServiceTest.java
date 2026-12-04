package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.member.controller.app.benefit.MemberExpirySubscriptionReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberExpirySubscriptionDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberExpirySubscriptionMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberExpirySubscriptionServiceTest {
    @InjectMocks private MemberExpirySubscriptionService service;
    @Mock private MemberExpirySubscriptionMapper subscriptionMapper;
    @Mock private MemberUserMapper memberUserMapper;
    @Spy private MemberExpiryNoticeProperties properties;

    @Test
    void save_shouldRejectSmsWithoutBoundMobile() {
        properties.setSmsEnabled(true);
        when(memberUserMapper.selectById(1L)).thenReturn(new MemberUserDO().setId(1L));

        assertThrows(ServiceException.class, () -> service.save(1L, new MemberExpirySubscriptionReqVO().setSmsEnabled(true)));

        verify(subscriptionMapper, never()).updateById(any(MemberExpirySubscriptionDO.class));
    }

    @Test
    void save_shouldRejectStaleWechatTemplate() {
        properties.setWechatEnabled(true); properties.setWechatTemplateId("new-template");
        when(memberUserMapper.selectById(1L)).thenReturn(new MemberUserDO().setId(1L));

        assertThrows(ServiceException.class, () -> service.save(1L, new MemberExpirySubscriptionReqVO().setWechatAccepted(true).setTemplateId("old-template")));
    }

    @Test
    void save_shouldAllowOptOutWhenChannelIsDisabled() {
        when(memberUserMapper.selectById(1L)).thenReturn(new MemberUserDO().setId(1L));
        when(subscriptionMapper.findByMemberId(1L)).thenReturn(new MemberExpirySubscriptionDO().setId(9L).setSmsEnabled(true));

        service.save(1L, new MemberExpirySubscriptionReqVO().setSmsEnabled(false));

        ArgumentCaptor<MemberExpirySubscriptionDO> captor = ArgumentCaptor.forClass(MemberExpirySubscriptionDO.class);
        verify(subscriptionMapper).updateById(captor.capture());
        assertEquals(false, captor.getValue().getSmsEnabled());
    }
}
