package co.yixiang.yshop.module.system.service.auth;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.system.api.social.dto.SocialUserRespDTO;
import co.yixiang.yshop.module.system.controller.admin.auth.vo.AuthSmsLoginReqVO;
import co.yixiang.yshop.module.system.controller.admin.auth.vo.AuthSocialLoginReqVO;
import co.yixiang.yshop.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import co.yixiang.yshop.module.system.dal.dataobject.user.AdminUserDO;
import co.yixiang.yshop.module.system.service.oauth2.OAuth2TokenService;
import co.yixiang.yshop.module.system.service.user.AdminUserService;
import co.yixiang.yshop.module.system.service.social.SocialUserService;
import co.yixiang.yshop.module.system.service.logger.LoginLogService;
import co.yixiang.yshop.module.system.api.sms.SmsCodeApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static co.yixiang.yshop.module.system.enums.ErrorCodeConstants.AUTH_LOGIN_USER_DISABLED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminDisabledLoginTest {
    private final AdminAuthServiceImpl service = new AdminAuthServiceImpl();
    private final AdminUserService users = mock(AdminUserService.class);
    private final OAuth2TokenService tokens = mock(OAuth2TokenService.class);
    private final SocialUserService social = mock(SocialUserService.class);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "userService", users);
        ReflectionTestUtils.setField(service, "oauth2TokenService", tokens);
        ReflectionTestUtils.setField(service, "socialUserService", social);
        ReflectionTestUtils.setField(service, "smsCodeApi", mock(SmsCodeApi.class));
        ReflectionTestUtils.setField(service, "loginLogService", mock(LoginLogService.class));
        when(tokens.createAccessToken(anyLong(), anyInt(), anyString(), any()))
                .thenReturn(new OAuth2AccessTokenDO().setAccessToken("must-not-be-issued"));
    }

    @Test
    void disabledSmsAccountDoesNotReceiveToken() {
        when(users.getUserByMobile("13800000001")).thenReturn(new AdminUserDO().setId(7L).setStatus(1));
        var error = assertThrows(ServiceException.class, () -> service.smsLogin(new AuthSmsLoginReqVO("13800000001", "123456")));
        assertEquals(AUTH_LOGIN_USER_DISABLED.getCode(), error.getCode());
        verifyNoInteractions(tokens);
    }

    @Test
    void disabledSocialAccountDoesNotReceiveToken() {
        when(social.getSocialUserByCode(anyInt(), anyInt(), anyString(), anyString()))
                .thenReturn(new SocialUserRespDTO("verified-openid", "name", "avatar", 7L));
        when(users.getUser(7L)).thenReturn(new AdminUserDO().setId(7L).setStatus(1));
        var req = new AuthSocialLoginReqVO();
        req.setType(10); req.setCode("verified-code"); req.setState("state");
        var error = assertThrows(ServiceException.class, () -> service.socialLogin(req));
        assertEquals(AUTH_LOGIN_USER_DISABLED.getCode(), error.getCode());
        verifyNoInteractions(tokens);
    }
}
