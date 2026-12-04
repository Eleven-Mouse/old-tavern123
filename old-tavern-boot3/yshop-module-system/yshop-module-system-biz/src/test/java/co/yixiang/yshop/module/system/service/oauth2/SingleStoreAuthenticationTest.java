package co.yixiang.yshop.module.system.service.oauth2;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.security.config.SecurityProperties;
import co.yixiang.yshop.framework.security.core.filter.TokenAuthenticationFilter;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.framework.web.config.WebProperties;
import co.yixiang.yshop.framework.web.core.handler.GlobalExceptionHandler;
import co.yixiang.yshop.framework.web.core.util.WebFrameworkUtils;
import co.yixiang.yshop.module.system.api.oauth2.OAuth2TokenApi;
import co.yixiang.yshop.module.system.api.oauth2.dto.OAuth2AccessTokenCheckRespDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SingleStoreAuthenticationTest {
    private final OAuth2TokenApi tokens = mock(OAuth2TokenApi.class);
    private final GlobalExceptionHandler errors = mock(GlobalExceptionHandler.class);
    private final TokenAuthenticationFilter filter = new TokenAuthenticationFilter(new SecurityProperties(), errors, tokens);

    @BeforeEach void setup() {
        new WebFrameworkUtils(new WebProperties());
        SecurityContextHolder.clearContext();
    }

    @AfterEach void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test void tokenAloneAuthenticatesAndKeepsShopAndScopes() throws Exception {
        when(tokens.checkAccessToken("valid")).thenReturn(token(2));
        filter.doFilter(request("/admin-api/system/user/page", "valid"), new MockHttpServletResponse(), (req, res) -> {
            var user = SecurityFrameworkUtils.getLoginUser();
            assertNotNull(user);
            assertEquals(8L, user.getId());
            assertEquals(1L, user.getShopId());
            assertEquals(List.of("read"), user.getScopes());
        });
    }

    @Test void memberTokenCannotAccessEmployeeApiEvenWithLegacyHeader() throws Exception {
        when(tokens.checkAccessToken("member")).thenReturn(token(1));
        when(errors.allExceptionHandler(any(), isA(AccessDeniedException.class)))
                .thenReturn(CommonResult.error(403, "错误的用户类型"));
        var request = request("/app-api/staff/order/list", "member");
        request.addHeader("tenant-id", "1");
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> fail("不能放行错误用户类型"));
        assertNull(SecurityFrameworkUtils.getLoginUser());
        verify(errors).allExceptionHandler(eq(request), isA(AccessDeniedException.class));
    }

    @Test void expiredTokenDoesNotCreateLoginState() throws Exception {
        when(tokens.checkAccessToken("expired")).thenThrow(new ServiceException(401, "访问令牌已过期"));
        filter.doFilter(request("/admin-api/system/user/page", "expired"), new MockHttpServletResponse(),
                (req, res) -> assertNull(SecurityFrameworkUtils.getLoginUser()));
    }

    @Test void missingTokenStaysAnonymous() throws Exception {
        filter.doFilter(request("/app-api/store/table/scan", null), new MockHttpServletResponse(),
                (req, res) -> assertNull(SecurityFrameworkUtils.getLoginUser()));
        verifyNoInteractions(tokens);
    }

    private OAuth2AccessTokenCheckRespDTO token(int userType) {
        return new OAuth2AccessTokenCheckRespDTO().setUserId(8L).setUserType(userType)
                .setShopId(1L).setScopes(List.of("read"));
    }

    private MockHttpServletRequest request(String path, String token) {
        var request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        if (token != null) request.addHeader("Authorization", "Bearer " + token);
        return request;
    }
}
