package co.yixiang.yshop.module.member.service.user;

import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.binarywang.wx.miniapp.bean.WxMaJscode2SessionResult;
import co.yixiang.yshop.module.member.controller.app.user.vo.*;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.system.api.sms.SmsCodeApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MemberProfileServiceTest {
    MemberUserMapper users = mock(MemberUserMapper.class);
    SmsCodeApi sms = mock(SmsCodeApi.class);
    WxMaService wx = mock(WxMaService.class, RETURNS_DEEP_STUBS);
    MemberProfileService service = new MemberProfileService(users, sms, wx);
    MemberUserDO member;

    @BeforeEach void setup() {
        member = MemberUserDO.builder().id(7L).status(0).nickname("原昵称").birthday("1995-01-02").build();
        when(users.selectOne(any())).thenReturn(member);
    }
    @Test void voluntaryProfileDoesNotRequirePhoneAvatarOrBirthdayAndPreservesOmittedFields() {
        var request = new AppMemberProfileReqVO(); request.setNickname("新昵称");
        service.update(7L, request);
        var saved = ArgumentCaptor.forClass(MemberUserDO.class); verify(users).updateById(saved.capture());
        assertEquals("新昵称", saved.getValue().getNickname());
        assertNull(saved.getValue().getBirthday()); assertNull(saved.getValue().getAvatar()); assertNull(saved.getValue().getMobile());
        assertEquals("1995-01-02", member.getBirthday()); verifyNoInteractions(sms, wx);
    }
    @Test void futureOrInventedDatesAreRejectedAndDisabledMemberCannotEdit() {
        var request = new AppMemberProfileReqVO(); request.setBirthday(LocalDate.now().plusDays(1).toString());
        assertThrows(RuntimeException.class, () -> service.update(7L, request));
        request.setBirthday("1995-02-30"); assertThrows(RuntimeException.class, () -> service.update(7L, request));
        member.setStatus(1); request.setBirthday(null); assertThrows(RuntimeException.class, () -> service.update(7L, request));
        verify(users, never()).updateById(any(MemberUserDO.class));
    }
    @Test void ordinaryLegacyProfileCannotChangeVerifiedPhone() {
        var legacy = new MemberUserServiceImpl(); ReflectionTestUtils.setField(legacy, "memberUserMapper", users);
        when(users.selectById(7L)).thenReturn(member);
        assertThrows(RuntimeException.class, () -> legacy.updateUserNickname(7L, "新昵称", "1995-01-02", 0, "avatar", "13800000001"));
        verify(users, never()).updateById(any(MemberUserDO.class));
    }
    @Test void phoneBindingRequiresSmsProofAndNeverMergesAnotherMember() {
        var request = new AppMemberBindMobileReqVO(); request.setMobile("13800000001"); request.setCode("123456");
        when(users.selectByMobile(request.getMobile())).thenReturn(MemberUserDO.builder().id(8L).build());
        assertThrows(RuntimeException.class, () -> service.bindMobile(7L, request));
        verify(sms).useSmsCode(argThat(value -> value.getScene() == 2 && value.getMobile().equals(request.getMobile())));
        verify(users, never()).updateById(any(MemberUserDO.class));
    }
    @Test void invalidSmsCannotBindAndValidProofBindsOnlyCurrentMember() {
        var request = new AppMemberBindMobileReqVO(); request.setMobile("13800000001"); request.setCode("123456");
        doThrow(new IllegalArgumentException("invalid code")).when(sms).useSmsCode(any());
        assertThrows(RuntimeException.class, () -> service.bindMobile(7L, request));
        verify(users, never()).updateById(any(MemberUserDO.class));
        reset(sms); service.bindMobile(7L, request);
        verify(users).updateById(argThat((MemberUserDO value) -> value.getId().equals(7L) && request.getMobile().equals(value.getMobile())));
    }
    @Test void wechatBindingUsesServerSessionAndRejectsOwnershipConflict() throws Exception {
        var session = new WxMaJscode2SessionResult(); session.setOpenid("server-openid");
        when(wx.getUserService().getSessionInfo("fresh-code")).thenReturn(session);
        when(users.selectOne(any())).thenReturn(member, null);
        service.bindWechat(7L, "fresh-code");
        verify(users).updateById(argThat((MemberUserDO value) -> value.getId().equals(7L) && "server-openid".equals(value.getRoutineOpenid())));
        reset(users); when(users.selectOne(any())).thenReturn(member, MemberUserDO.builder().id(8L).build());
        assertThrows(RuntimeException.class, () -> service.bindWechat(7L, "fresh-code"));
        verify(users, never()).updateById(any(MemberUserDO.class));
    }
}
