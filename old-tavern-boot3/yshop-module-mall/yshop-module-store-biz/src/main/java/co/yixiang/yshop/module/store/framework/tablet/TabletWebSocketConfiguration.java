package co.yixiang.yshop.module.store.framework.tablet;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.config.AuthorizeRequestsCustomizer;
import co.yixiang.yshop.module.store.service.tablet.TabletSnapshotService;
import co.yixiang.yshop.module.store.service.tablet.TabletDeviceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import java.util.Map;

@Configuration
@EnableWebSocket
public class TabletWebSocketConfiguration {
    @Bean
    public AuthorizeRequestsCustomizer tabletSocketSecurity() {
        return new AuthorizeRequestsCustomizer() {
            @Override public void customize(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry registry) {
                registry.requestMatchers("/tablet/ws").permitAll();
            }
        };
    }

    @Bean
    public WebSocketConfigurer tabletSocketConfigurer(TabletSnapshotService snapshots, TabletSocketRegistry sockets, ObjectMapper json, TabletDeviceService devices) {
        // 独立通道不注册进管理员会话集合；设备凭证只在消息体中发送，避免进入 URL 日志。
        TextWebSocketHandler handler = new TextWebSocketHandler() {
            @Override public void afterConnectionEstablished(WebSocketSession session) {
                session.setTextMessageSizeLimit(1024);
            }
            @Override protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                try {
                    var request = json.readTree(message.getPayload());
                    if ("ping".equals(request.path("type").asText())) {
                        var device = devices.authenticate(request.path("token").asText());
                        sockets.bind(session, device.getShopId());
                        synchronized (session) { session.sendMessage(new TextMessage("{\"type\":\"pong\"}")); }
                        return;
                    }
                    if (!"snapshot".equals(request.path("type").asText())) { session.close(CloseStatus.BAD_DATA); return; }
                    long now = System.currentTimeMillis();
                    long last = (long) session.getAttributes().getOrDefault("last", 0L);
                    if (now - last < 500) return;
                    session.getAttributes().put("last", now);
                    String token = request.path("token").asText();
                    var snapshot = snapshots.snapshot(token);
                    sockets.bind(session, snapshot.getShopId());
                    long sequence = (long) session.getAttributes().getOrDefault("sequence", 0L) + 1;
                    session.getAttributes().put("sequence", sequence);
                    synchronized (session) {
                        session.sendMessage(new TextMessage(json.writeValueAsString(Map.of(
                                "type", "tablet-snapshot", "sequence", sequence, "data", snapshot))));
                    }
                } catch (Exception e) {
                    Throwable cause = e;
                    while (cause.getCause() != null) cause = cause.getCause();
                    if (cause instanceof ServiceException se && Integer.valueOf(401).equals(se.getCode())) {
                        session.close(new CloseStatus(1008, "Device revoked or expired"));
                    } else {
                        session.close(CloseStatus.SERVER_ERROR);
                    }
                }
            }
            @Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) { sockets.unbind(session); }
            @Override public void handleTransportError(WebSocketSession session, Throwable exception) { sockets.unbind(session); }
        };
        return registry -> registry.addHandler(handler, "/tablet/ws").setAllowedOriginPatterns("*");
    }
}
