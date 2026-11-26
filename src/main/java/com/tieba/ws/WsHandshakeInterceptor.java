package com.tieba.ws;

import com.tieba.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * WebSocket 握手鉴权（技术项 T17）。
 *
 * <p><b>为什么 token 只能放 URL：</b>浏览器原生 {@code WebSocket} API
 * <b>不支持自定义请求头</b>，所以 JWT 不能放 {@code Authorization} 头，只能走查询参数
 * {@code ws://host/ws?token=xxx}。详见 docs/02 第 7.1.3 节的方案对比。
 *
 * <p><b>已知局限（要主动写进文档）：</b>token 出现在 URL 中会被记录到访问日志，
 * 生产环境不安全。课程作业采用此方案，并在此明确记录该取舍。
 *
 * <p>握手成功后把 userId 写入 {@code session.getAttributes()}，供
 * {@link WsSessionManager} 与 {@link NotificationWebSocketHandler} 使用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WsHandshakeInterceptor implements HandshakeInterceptor {

    public static final String ATTR_USER_ID = "userId";
    public static final String ATTR_USERNAME = "username";

    private final JwtUtil jwtUtil;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String token = UriComponentsBuilder.fromUri(request.getURI())
                .build()
                .getQueryParams()
                .getFirst("token");

        if (token == null || token.isBlank()) {
            log.debug("WebSocket 握手被拒：缺少 token");
            return false;
        }
        JwtUtil.Claims claims = jwtUtil.parse(token);
        if (claims == null) {
            log.debug("WebSocket 握手被拒：token 无效或已过期");
            return false;
        }
        attributes.put(ATTR_USER_ID, claims.userId());
        attributes.put(ATTR_USERNAME, claims.username());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // 无需处理
    }
}
