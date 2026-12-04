package co.yixiang.yshop.framework.websocket.core.sender;

import org.springframework.web.socket.WebSocketSession;

/** 在实际发送节点逐个会话核验接收权限。 */
public interface WebSocketMessageAuthorization {
    boolean canReceive(WebSocketSession session, String messageType, String content);
}
