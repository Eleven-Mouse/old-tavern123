package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.websocket.core.session.WebSocketSessionManagerImpl;
import co.yixiang.yshop.module.order.framework.staff.StaffSocketConfiguration;
import co.yixiang.yshop.module.system.api.oauth2.OAuth2TokenApi;
import co.yixiang.yshop.module.system.api.oauth2.dto.OAuth2AccessTokenCheckRespDTO;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistration;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import java.util.HashMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StaffSocketConfigurationTest {
    @Test void authenticatesBeforeRegistrationAndRejectsRevokedToken() throws Exception {
        var tokens = mock(OAuth2TokenApi.class);
        var permissions = mock(PermissionApi.class);
        var sessions = new WebSocketSessionManagerImpl();
        var user = new OAuth2AccessTokenCheckRespDTO();
        user.setUserId(3L); user.setUserType(UserTypeEnum.ADMIN.getValue()); user.setShopId(0L);
        when(tokens.checkAccessToken("secret")).thenReturn(user);
        when(permissions.hasAnyPermissions(3L, "order:dine-order:query")).thenReturn(true);
        var config = new StaffSocketConfiguration();
        var registry = mock(WebSocketHandlerRegistry.class);
        var registration = mock(WebSocketHandlerRegistration.class);
        var captor = org.mockito.ArgumentCaptor.forClass(WebSocketHandler.class);
        when(registry.addHandler(captor.capture(), eq("/staff/ws"))).thenReturn(registration);
        when(registration.setAllowedOriginPatterns(any(String[].class))).thenReturn(registration);
        config.staffSocketConfigurer(tokens, permissions, sessions, new ObjectMapper()).registerWebSocketHandlers(registry);
        var session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("s1");
        when(session.getAttributes()).thenReturn(new HashMap<>());
        var handler = captor.getValue();
        handler.afterConnectionEstablished(session);
        assertTrue(sessions.getSessionList(UserTypeEnum.ADMIN.getValue()).isEmpty());
        handler.handleMessage(session, new TextMessage("{\"type\":\"ping\",\"token\":\"secret\"}"));
        assertEquals(1, sessions.getSessionList(UserTypeEnum.ADMIN.getValue(), 3L).size());
        verify(session).sendMessage(new TextMessage("pong"));
        var authorization = config.staffSocketTokenAuthorization(tokens, permissions);
        assertTrue(authorization.canReceive(session, "order-sync", "{}"));
        when(permissions.hasAnyPermissions(3L, "order:dine-order:query")).thenReturn(false);
        assertFalse(authorization.canReceive(session, "order-sync", "{}"));
        when(permissions.hasAnyPermissions(3L, "order:dine-order:query")).thenReturn(true);
        when(tokens.checkAccessToken("secret")).thenThrow(new IllegalStateException("revoked"));
        assertFalse(authorization.canReceive(session, "order-sync", "{}"));
        handler.handleMessage(session, new TextMessage("{\"type\":\"ping\",\"token\":\"secret\"}"));
        verify(session, times(3)).close(CloseStatus.POLICY_VIOLATION);
        handler.afterConnectionClosed(session, CloseStatus.POLICY_VIOLATION);
        assertTrue(sessions.getSessionList(UserTypeEnum.ADMIN.getValue(), 3L).isEmpty());
    }
}
