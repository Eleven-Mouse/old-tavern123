package co.yixiang.yshop.module.member.service.auth;

import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.binarywang.wx.miniapp.api.WxMaUserService;
import cn.binarywang.wx.miniapp.bean.WxMaJscode2SessionResult;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.member.controller.app.auth.vo.AppAuthSmsLoginReqVO;
import co.yixiang.yshop.module.member.controller.app.auth.vo.AppWeixinMiniLoginVO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.member.dal.redis.order.MiniRedisDAO;
import co.yixiang.yshop.module.member.service.user.MemberUserService;
import co.yixiang.yshop.module.system.api.logger.LoginLogApi;
import co.yixiang.yshop.module.system.api.oauth2.OAuth2TokenApi;
import co.yixiang.yshop.module.system.api.oauth2.dto.OAuth2AccessTokenRespDTO;
import co.yixiang.yshop.module.system.api.sms.SmsCodeApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static co.yixiang.yshop.module.member.enums.ErrorCodeConstants.AUTH_LOGIN_USER_DISABLED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MemberLoginSafetyTest {
    private final MemberAuthServiceImpl service = new MemberAuthServiceImpl();
    private final MemberUserService users = mock(MemberUserService.class);
    private final MemberUserMapper mapper = mock(MemberUserMapper.class);
    private final OAuth2TokenApi tokens = mock(OAuth2TokenApi.class);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "userService", users);
        ReflectionTestUtils.setField(service, "userMapper", mapper);
        ReflectionTestUtils.setField(service, "oauth2TokenApi", tokens);
        ReflectionTestUtils.setField(service, "smsCodeApi", mock(SmsCodeApi.class));
        ReflectionTestUtils.setField(service, "loginLogApi", mock(LoginLogApi.class));
        when(tokens.createAccessToken(any())).thenReturn(new OAuth2AccessTokenRespDTO().setAccessToken("token"));
    }

    @Test
    void smsUsesVerifiedMobileAndNeverBindsClientOpenid() {
        var verified = MemberUserDO.builder().id(10L).mobile("13800000001").status(0).build();
        var victim = MemberUserDO.builder().id(20L).mobile("13800000002").status(0).build();
        when(mapper.selectOne(any())).thenReturn(victim);
        when(users.createUserIfAbsent(eq(verified.getMobile()), any(), eq("routine"))).thenReturn(verified);
        when(tokens.createAccessToken(any())).thenAnswer(call -> {
            var req = (co.yixiang.yshop.module.system.api.oauth2.dto.OAuth2AccessTokenCreateReqDTO) call.getArgument(0);
            assertEquals(verified.getId(), req.getUserId());
            return new OAuth2AccessTokenRespDTO().setAccessToken("verified-token");
        });

        var result = service.smsLogin(request("victim-openid"));

        assertEquals("verified-token", result.getAccessToken());
        verify(mapper, never()).selectOne(any());
        verify(users, never()).updateById(any(MemberUserDO.class));
    }

    @Test
    void disabledSmsMemberCannotReceiveToken() {
        when(users.createUserIfAbsent(anyString(), any(), anyString()))
                .thenReturn(MemberUserDO.builder().id(10L).mobile("13800000001").status(1).build());
        var error = assertThrows(ServiceException.class, () -> service.smsLogin(request(null)));
        assertEquals(AUTH_LOGIN_USER_DISABLED.getCode(), error.getCode());
        verifyNoInteractions(tokens);
    }

    @Test
    void enabledSmsMemberCanLoginWithoutOpenid() {
        when(users.createUserIfAbsent(anyString(), any(), anyString()))
                .thenReturn(MemberUserDO.builder().id(10L).mobile("13800000001").status(0).build());
        assertEquals("token", service.smsLogin(request(null)).getAccessToken());
        verify(mapper, never()).selectOne(any());
    }

    @Test
    void disabledWechatMemberCannotReceiveToken() throws Exception {
        var wx = mock(WxMaService.class);
        var wxUsers = mock(WxMaUserService.class);
        when(wx.getUserService()).thenReturn(wxUsers);
        var session = new WxMaJscode2SessionResult();
        session.setOpenid("verified-openid");
        session.setSessionKey("server-only-key");
        when(wxUsers.getSessionInfo("fresh-code")).thenReturn(session);
        when(mapper.selectOne(any())).thenReturn(MemberUserDO.builder().id(10L).status(1).build());
        ReflectionTestUtils.setField(service, "wxMaService", wx);
        ReflectionTestUtils.setField(service, "miniRedisDAO", mock(MiniRedisDAO.class));
        var req = new AppWeixinMiniLoginVO();
        req.setCode("fresh-code");

        var error = assertThrows(ServiceException.class, () -> service.weixinMiniAppLogin2(req));

        assertEquals(AUTH_LOGIN_USER_DISABLED.getCode(), error.getCode());
        verifyNoInteractions(tokens);
    }

    private AppAuthSmsLoginReqVO request(String openid) {
        return AppAuthSmsLoginReqVO.builder().mobile("13800000001").code("123456")
                .from("routine").openid(openid).build();
    }

    @Test
    void newWechatLoginUsesServerIdentityAndNeverPublishesSessionKey() throws Exception {
        var wx = mock(WxMaService.class);
        var wxUsers = mock(WxMaUserService.class);
        when(wx.getUserService()).thenReturn(wxUsers);
        var session = new WxMaJscode2SessionResult();
        session.setOpenid("server-verified-openid");
        session.setSessionKey("server-secret");
        when(wxUsers.getSessionInfo("fresh-code")).thenReturn(session);
        when(users.createWechatUserIfAbsent(eq("server-verified-openid"), any()))
                .thenReturn(MemberUserDO.builder().id(12L).status(0).build());
        ReflectionTestUtils.setField(service, "wxMaService", wx);
        var result = service.wechatCodeLogin(AppWeixinMiniLoginVO.builder().code("fresh-code").build());
        assertEquals("token", result.getAccessToken());
        assertEquals(12L, result.getUserInfo().getId());
        assertEquals("server-verified-openid", result.getOpenId());
        verify(mapper, never()).insert(any(MemberUserDO.class));
    }

    @Test
    void emptyWechatIdentityCannotCreateAccountOrToken() throws Exception {
        var wx = mock(WxMaService.class);
        var wxUsers = mock(WxMaUserService.class);
        when(wx.getUserService()).thenReturn(wxUsers);
        when(wxUsers.getSessionInfo("bad-code")).thenReturn(new WxMaJscode2SessionResult());
        ReflectionTestUtils.setField(service, "wxMaService", wx);
        assertThrows(ServiceException.class, () -> service.wechatCodeLogin(AppWeixinMiniLoginVO.builder().code("bad-code").build()));
        verify(users, never()).createWechatUserIfAbsent(anyString(), any());
        verifyNoInteractions(tokens);
    }
}
