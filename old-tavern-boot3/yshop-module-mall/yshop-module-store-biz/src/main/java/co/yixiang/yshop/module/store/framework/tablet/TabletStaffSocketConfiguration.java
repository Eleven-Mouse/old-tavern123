package co.yixiang.yshop.module.store.framework.tablet;

import co.yixiang.yshop.framework.security.config.AuthorizeRequestsCustomizer;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Configuration
public class TabletStaffSocketConfiguration {
    @Bean
    public AuthorizeRequestsCustomizer tabletStaffSocketSecurity() {
        return new AuthorizeRequestsCustomizer() {
            @Override public void customize(org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer<org.springframework.security.config.annotation.web.builders.HttpSecurity>.AuthorizationManagerRequestMatcherRegistry registry) {
                registry.requestMatchers("/tablet/staff/ws").permitAll();
            }
        };
    }

    @Bean
    public WebSocketConfigurer tabletStaffSocketConfigurer(TabletStaffIdentity identity, TabletSocketRegistry sockets, ObjectMapper json) {
        var handler = new TextWebSocketHandler() {
            @Override public void afterConnectionEstablished(WebSocketSession session) { session.setTextMessageSizeLimit(4096); }
            @Override protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                try {
                    var payload = json.readTree(message.getPayload());
                    if (!"ping".equals(payload.path("type").asText())) { session.close(CloseStatus.BAD_DATA); return; }
                    String token = payload.path("token").asText();
                    Long shop = identity.requireShop(token);
                    session.getAttributes().put("tabletStaffToken", token);
                    sockets.bind(session, shop);
                    synchronized (session) { session.sendMessage(new TextMessage("{\"type\":\"pong\"}")); }
                } catch (Exception e) { sockets.unbind(session); session.close(CloseStatus.POLICY_VIOLATION); }
            }
            @Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) { sockets.unbind(session); }
            @Override public void handleTransportError(WebSocketSession session, Throwable exception) { sockets.unbind(session); }
        };
        return registry -> registry.addHandler(handler, "/tablet/staff/ws").setAllowedOriginPatterns("*");
    }
}
