package co.yixiang.yshop.module.order.framework.staff;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.security.config.AuthorizeRequestsCustomizer;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.websocket.core.sender.WebSocketMessageAuthorization;
import co.yixiang.yshop.framework.websocket.core.session.WebSocketSessionManager;
import co.yixiang.yshop.framework.websocket.core.util.WebSocketFrameworkUtils;
import co.yixiang.yshop.module.system.api.oauth2.OAuth2TokenApi;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Configuration
public class StaffSocketConfiguration {
    private static final String TOKEN = "staffSocketToken";
    private static final String REGISTERED = "staffSocketRegistered";

    private static void unregister(WebSocketSessionManager sessions, WebSocketSession session) {
        if (session.getAttributes().remove(REGISTERED) != null) sessions.removeSession(session);
    }

    @Bean public AuthorizeRequestsCustomizer staffSocketSecurity() {
        return new AuthorizeRequestsCustomizer() {
            @Override public void customize(org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer<org.springframework.security.config.annotation.web.builders.HttpSecurity>.AuthorizationManagerRequestMatcherRegistry registry) {
                registry.requestMatchers("/staff/ws").permitAll();
            }
        };
    }

    @Bean public WebSocketConfigurer staffSocketConfigurer(OAuth2TokenApi tokens, PermissionApi permissions,
                                                           WebSocketSessionManager sessions, ObjectMapper json) {
        var handler = new TextWebSocketHandler() {
            @Override public void afterConnectionEstablished(WebSocketSession session) { session.setTextMessageSizeLimit(4096); }
            @Override protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                try {
                    var input = json.readTree(message.getPayload());
                    if (!"ping".equals(input.path("type").asText())) { session.close(CloseStatus.BAD_DATA); return; }
                    String token = input.path("token").asText();
                    var user = tokens.checkAccessToken(token);
                    if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())
                            || !permissions.hasAnyPermissions(user.getUserId(), "order:dine-order:query")) throw new IllegalStateException();
                    var existing = WebSocketFrameworkUtils.getLoginUser(session);
                    if (existing != null && (!existing.getId().equals(user.getUserId()) || !token.equals(session.getAttributes().get(TOKEN)))) throw new IllegalStateException();
                    if (existing == null) {
                        session.getAttributes().put(TOKEN, token);
                        WebSocketFrameworkUtils.setLoginUser(new LoginUser().setId(user.getUserId()).setUserType(user.getUserType()).setShopId(user.getShopId()), session.getAttributes());
                        sessions.addSession(session);
                        session.getAttributes().put(REGISTERED, true);
                    }
                    synchronized (session) { session.sendMessage(new TextMessage("pong")); }
                } catch (Exception e) { unregister(sessions, session); session.close(CloseStatus.POLICY_VIOLATION); }
            }
            @Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) { unregister(sessions, session); }
            @Override public void handleTransportError(WebSocketSession session, Throwable exception) { unregister(sessions, session); }
        };
        return registry -> registry.addHandler(handler, "/staff/ws").setAllowedOriginPatterns("*");
    }

    @Bean public WebSocketMessageAuthorization staffSocketTokenAuthorization(OAuth2TokenApi tokens, PermissionApi permissions) {
        return (session, type, content) -> {
            Object value = session.getAttributes().get(TOKEN);
            if (!(value instanceof String token)) return true;
            try {
                var user = tokens.checkAccessToken(token);
                var login = WebSocketFrameworkUtils.getLoginUser(session);
                if (user != null && login != null && user.getUserId().equals(login.getId())
                        && UserTypeEnum.ADMIN.getValue().equals(user.getUserType())
                        && permissions.hasAnyPermissions(user.getUserId(), "order:dine-order:query")) return true;
            } catch (Exception ignored) { }
            try { session.close(CloseStatus.POLICY_VIOLATION); } catch (Exception ignored) { }
            return false;
        };
    }
}
