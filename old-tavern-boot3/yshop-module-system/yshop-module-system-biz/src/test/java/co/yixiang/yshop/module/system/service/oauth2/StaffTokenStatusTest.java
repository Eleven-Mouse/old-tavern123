package co.yixiang.yshop.module.system.service.oauth2;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import co.yixiang.yshop.module.system.dal.dataobject.oauth2.OAuth2RefreshTokenDO;
import co.yixiang.yshop.module.system.dal.dataobject.user.AdminUserDO;
import co.yixiang.yshop.module.system.dal.mysql.oauth2.OAuth2RefreshTokenMapper;
import co.yixiang.yshop.module.system.dal.mysql.oauth2.OAuth2AccessTokenMapper;
import co.yixiang.yshop.module.system.dal.redis.oauth2.OAuth2AccessTokenRedisDAO;
import co.yixiang.yshop.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffTokenStatusTest {
    final OAuth2TokenServiceImpl service=new OAuth2TokenServiceImpl();
    final OAuth2AccessTokenRedisDAO cache=mock(OAuth2AccessTokenRedisDAO.class);
    final AdminUserService users=mock(AdminUserService.class);
    final OAuth2RefreshTokenMapper refresh=mock(OAuth2RefreshTokenMapper.class);
    final OAuth2AccessTokenMapper access=mock(OAuth2AccessTokenMapper.class);
    OAuth2AccessTokenDO token;
    @BeforeEach void setup() {
        ReflectionTestUtils.setField(service,"oauth2AccessTokenRedisDAO",cache);
        ReflectionTestUtils.setField(service,"adminUserService",users);
        ReflectionTestUtils.setField(service,"oauth2RefreshTokenMapper",refresh);
        ReflectionTestUtils.setField(service,"oauth2AccessTokenMapper",access);
        token=new OAuth2AccessTokenDO().setAccessToken("token").setUserId(3L).setUserType(2).setExpiresTime(LocalDateTime.now().plusDays(1));
        when(cache.get("token")).thenReturn(token);
    }
    @Test void cachedTokenDoesNotBypassDisabledOrDeletedStaff() {
        when(users.getUser(3L)).thenReturn(new AdminUserDO().setId(3L).setStatus(1));
        assertEquals(401,assertThrows(ServiceException.class,()->service.checkAccessToken("token")).getCode());
        when(users.getUser(3L)).thenReturn(null);
        assertEquals(401,assertThrows(ServiceException.class,()->service.checkAccessToken("token")).getCode());
    }
    @Test void enabledStaffAndUnchangedMemberTokenRemainValid() {
        when(users.getUser(3L)).thenReturn(new AdminUserDO().setId(3L).setStatus(0));
        assertSame(token,service.checkAccessToken("token"));
        reset(users); token.setUserType(1);
        assertSame(token,service.checkAccessToken("token")); verifyNoInteractions(users);
    }
    @Test void disabledStaffCannotRefreshAnExistingSession() {
        when(refresh.selectByRefreshToken("refresh")).thenReturn(new OAuth2RefreshTokenDO().setUserId(3L).setUserType(2));
        when(users.getUser(3L)).thenReturn(new AdminUserDO().setId(3L).setStatus(1));
        assertEquals(401,assertThrows(ServiceException.class,()->service.refreshAccessToken("refresh","client")).getCode());
    }
    @Test void logoutRemovesBothCachedAndStoredCredentials() {
        token.setId(10L).setRefreshToken("refresh");
        when(access.selectByAccessToken("token")).thenReturn(token, null);
        when(cache.get("token")).thenReturn(null);
        assertSame(token, service.removeAccessToken("token"));
        verify(access).deleteById(10L);
        verify(cache).delete("token");
        verify(refresh).deleteByRefreshToken("refresh");
        assertEquals(401, assertThrows(ServiceException.class, () -> service.checkAccessToken("token")).getCode());
    }
}
