package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.framework.tablet.TabletStaffIdentity;
import co.yixiang.yshop.module.store.framework.tablet.TabletSocketRegistry;
import co.yixiang.yshop.module.system.api.oauth2.OAuth2TokenApi;
import co.yixiang.yshop.module.system.api.oauth2.dto.OAuth2AccessTokenCheckRespDTO;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.WebSocketSession;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TabletStaffIdentityTest {
    @Test void rechecksTokenAndEveryPermissionEachTime() {
        var tokens = mock(OAuth2TokenApi.class);
        var permissions = mock(PermissionApi.class);
        var scope = mock(TabletStoreScope.class);
        when(scope.tableShopId()).thenReturn(4L);
        var user = new OAuth2AccessTokenCheckRespDTO();
        user.setUserId(3L); user.setUserType(UserTypeEnum.ADMIN.getValue()); user.setShopId(0L);
        when(tokens.checkAccessToken("staff")).thenReturn(user);
        when(permissions.hasAnyPermissions(eq(3L), anyString())).thenReturn(true);
        var identity = new TabletStaffIdentity(tokens, permissions, scope);
        assertEquals(4L, identity.requireShop("staff"));
        when(permissions.hasAnyPermissions(3L, "order:dine-order:production")).thenReturn(false);
        assertThrows(ServiceException.class, () -> identity.requireShop("staff"));
        verify(tokens, times(2)).checkAccessToken("staff");
    }

    @Test void revokedStaffReceivesNoRefreshAndConnectionCloses() throws Exception {
        var identity = mock(TabletStaffIdentity.class);
        var registry = new TabletSocketRegistry(new ObjectMapper());
        ReflectionTestUtils.setField(registry, "staffIdentity", identity);
        var session = mock(WebSocketSession.class);
        var attributes = new java.util.HashMap<String, Object>();
        attributes.put("tabletStaffToken", "staff");
        when(session.getAttributes()).thenReturn(attributes);
        registry.bind(session, 4L);
        when(identity.requireShop("staff")).thenThrow(new ServiceException(403, "已撤权"));
        registry.refresh(4L);
        verify(session).close(org.springframework.web.socket.CloseStatus.POLICY_VIOLATION);
        verify(session, never()).sendMessage(any());
    }
}
