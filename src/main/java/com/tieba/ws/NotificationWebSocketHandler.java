package com.tieba.ws;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * 通知 WebSocket 处理器（技术项 T16）。
 *
 * <p>职责：
 * <ul>
 *   <li>连接建立 → 注册到 {@link WsSessionManager}</li>
 *   <li>收到 {@code {"type":"ping"}} → 刷新活跃时间并回 pong</li>
 *   <li>连接关闭 → 从会话表移除（防止内存泄漏）</li>
 * </ul>
 *
 * <p>业务推送是<b>服务端主动</b>发起的，不依赖客户端请求（见 {@code NotificationService}）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationWebSocketHandler extends TextWebSocketHandler {

    private final WsSessionManager sessionManager;
    private final ObjectMapper objectMapper;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = (Long) session.getAttributes().get(WsHandshakeInterceptor.ATTR_USER_ID);
        if (userId == null) {
            try {
                session.close(CloseStatus.NOT_ACCEPTABLE);
            } catch (Exception ignore) {
                // 忽略
            }
            return;
        }
        sessionManager.add(userId, session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        // 任何一帧都算"活着"
        sessionManager.touch(session);
        try {
            JsonNode node = objectMapper.readTree(message.getPayload());
            String type = node.path("type").asText("");
            if ("ping".equalsIgnoreCase(type)) {
                sessionManager.sendPong(session);
            }
        } catch (Exception e) {
            log.debug("收到无法解析的 WebSocket 消息：{}", e.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessionManager.remove(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("WebSocket 传输异常，关闭会话：{}", exception.getMessage());
        sessionManager.remove(session);
        try {
            session.close(CloseStatus.SERVER_ERROR);
        } catch (Exception ignore) {
            // 忽略
        }
    }
}
