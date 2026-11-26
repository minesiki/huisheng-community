package com.tieba.config;

import com.tieba.ws.NotificationWebSocketHandler;
import com.tieba.ws.WsHandshakeInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * WebSocket 配置（技术项 T16 / T17）。
 *
 * <p>端点：{@code ws://localhost:8081/ws?token=<JWT>}
 *
 * <p>这里只注册原生 WebSocket（不用 STOMP）：课程项目里消息方向是"服务端单向推送"，
 * 用原生 handler 最轻，也便于讲清握手鉴权与会话管理。
 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final NotificationWebSocketHandler notificationHandler;
    private final WsHandshakeInterceptor handshakeInterceptor;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(notificationHandler, "/ws")
                .addInterceptors(handshakeInterceptor)
                // 开发期允许任意来源（前端 5173 端口）；生产应改为具体域名白名单
                .setAllowedOriginPatterns("*");
    }
}
