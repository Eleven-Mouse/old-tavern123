package co.yixiang.yshop.module.store.framework.tablet;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 仅登记已完成设备凭证校验的连接，按门店推送刷新信号。 */
@Component
@RequiredArgsConstructor
public class TabletSocketRegistry {
    private final ObjectMapper json;
    @jakarta.annotation.Resource private TabletStaffIdentity staffIdentity;
    private final ConcurrentHashMap<Long, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();

    public void bind(WebSocketSession session, Long shopId) {
        unbind(session);
        session.getAttributes().put("tabletShopId", shopId);
        sessions.computeIfAbsent(shopId, key -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void unbind(WebSocketSession session) {
        Object shopId = session.getAttributes().remove("tabletShopId");
        if (shopId instanceof Long id) {
            Set<WebSocketSession> shopSessions = sessions.get(id);
            if (shopSessions != null) shopSessions.remove(session);
        }
    }

    public void refresh(Long shopId) {
        refreshWithTiming(shopId, null);
    }

    public void refreshWithTiming(Long shopId, co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace timing) {
        Set<WebSocketSession> shopSessions = sessions.get(shopId);
        if (timing != null) {
            timing = timing.sending();
            org.slf4j.LoggerFactory.getLogger(getClass()).info("ORDER_TIMING {}",
                    co.yixiang.yshop.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(
                            "stage", "notify_send", "client", "tablet", "traceId", timing.traceId(),
                            "at", timing.sentAt(), "localSessions", shopSessions == null ? 0 : shopSessions.size())));
        }
        if (shopSessions == null) return;
        String payload;
        try { payload = json.writeValueAsString(timing == null ? java.util.Map.of("type", "tablet-refresh")
                : java.util.Map.of("type", "tablet-refresh", "timing", timing)); }
        catch (Exception e) { throw new IllegalStateException("平板刷新消息序列化失败", e); }
        for (WebSocketSession session : shopSessions) {
            try {
                Object token = session.getAttributes().get("tabletStaffToken");
                if (token instanceof String staffToken && !shopId.equals(staffIdentity.requireShop(staffToken))) {
                    session.close(org.springframework.web.socket.CloseStatus.POLICY_VIOLATION);
                    unbind(session);
                    continue;
                }
                synchronized (session) {
                    if (session.isOpen()) session.sendMessage(new TextMessage(payload)); else unbind(session);
                }
            } catch (Exception ignored) {
                try { session.close(org.springframework.web.socket.CloseStatus.POLICY_VIOLATION); } catch (Exception closeIgnored) { }
                unbind(session);
            }
        }
    }

    /** 新客户端直接合并订单；随后补发旧刷新信号，避免未升级终端停更。 */
    public void syncOrder(Long shopId, java.util.Map<String, Object> order,
                          co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace timing) {
        String eventId = java.util.UUID.randomUUID().toString();
        java.util.Map<String, Object> delta = new java.util.LinkedHashMap<>();
        delta.put("type", "tablet-order-sync");
        delta.put("eventId", eventId);
        delta.put("order", order);
        if (timing != null) {
            timing = timing.sending();
            delta.put("timing", timing);
        }
        send(shopId, delta);
        java.util.Map<String, Object> fallback = new java.util.LinkedHashMap<>();
        fallback.put("type", "tablet-refresh");
        fallback.put("eventId", eventId);
        send(shopId, fallback);
    }

    private void send(Long shopId, java.util.Map<String, Object> message) {
        Set<WebSocketSession> shopSessions = sessions.get(shopId);
        if (shopSessions == null) return;
        String payload;
        try { payload = json.writeValueAsString(message); }
        catch (Exception e) { throw new IllegalStateException("平板同步消息序列化失败", e); }
        for (WebSocketSession session : shopSessions) {
            try {
                Object token = session.getAttributes().get("tabletStaffToken");
                if (token instanceof String staffToken && !shopId.equals(staffIdentity.requireShop(staffToken))) {
                    session.close(org.springframework.web.socket.CloseStatus.POLICY_VIOLATION); unbind(session); continue;
                }
                synchronized (session) {
                    if (session.isOpen()) session.sendMessage(new TextMessage(payload)); else unbind(session);
                }
            } catch (Exception ignored) {
                try { session.close(org.springframework.web.socket.CloseStatus.POLICY_VIOLATION); } catch (Exception closeIgnored) { }
                unbind(session);
            }
        }
    }
}
