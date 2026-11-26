package com.tieba.ws;

import tools.jackson.databind.ObjectMapper;
import com.tieba.dto.vo.WsMessageVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket 在线会话管理（技术项 T17）。
 *
 * <p>结构是 {@code Map<userId, Set<WebSocketSession>>}，支持同一用户多端登录、多端同时收到推送。
 *
 * <p><b>与事务的关系：</b>推送只应在业务事务<b>提交之后</b>发生。调用方统一走
 * {@code NotificationService.saveAndPush}，它注册了 {@code afterCommit} 回调。
 * 若在提交前推送，用户可能收到"你被回复了"却查不到数据。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WsSessionManager {

    private final ObjectMapper objectMapper;

    /** userId -> 该用户的所有在线会话 */
    private final Map<Long, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();

    /** sessionId -> 最后收到任意帧的时间戳，用于服务端心跳超时回收 */
    private final Map<String, Long> lastActiveTime = new ConcurrentHashMap<>();

    /** 服务端判定死连接的空闲阈值：3 个心跳周期（客户端每 30 秒发一次 ping） */
    private static final long IDLE_TIMEOUT_MILLIS = 90_000L;

    // ---------------- 会话生命周期 ----------------

    public void add(Long userId, WebSocketSession session) {
        sessions.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(session);
        touch(session);
        log.debug("WebSocket 连接建立：userId={} sessionId={} 当前在线用户数={}",
                userId, session.getId(), sessions.size());
    }

    public void remove(WebSocketSession session) {
        Long userId = userIdOf(session);
        if (userId != null) {
            Set<WebSocketSession> set = sessions.get(userId);
            if (set != null) {
                set.remove(session);
                if (set.isEmpty()) {
                    sessions.remove(userId);
                }
            }
        }
        lastActiveTime.remove(session.getId());
        log.debug("WebSocket 连接关闭：sessionId={} 当前在线用户数={}", session.getId(), sessions.size());
    }

    public void touch(WebSocketSession session) {
        lastActiveTime.put(session.getId(), System.currentTimeMillis());
    }

    public boolean isOnline(Long userId) {
        Set<WebSocketSession> set = sessions.get(userId);
        return set != null && !set.isEmpty();
    }

    public int onlineUserCount() {
        return sessions.size();
    }

    // ---------------- 推送 ----------------

    /**
     * 推送给某个用户；用户不在线时什么都不做（消息已在数据库里，重连后可补全）。
     */
    public void push(Long userId, WsMessageVO message) {
        Set<WebSocketSession> set = sessions.get(userId);
        if (set == null || set.isEmpty()) {
            log.debug("用户 {} 不在线，跳过推送（消息已落库）", userId);
            return;
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(message);
        } catch (Exception e) {
            log.warn("推送消息序列化失败：{}", e.getMessage());
            return;
        }
        for (WebSocketSession session : set) {
            send(session, json);
        }
    }

    private void send(WebSocketSession session, String json) {
        try {
            if (session.isOpen()) {
                synchronized (session) {   // WebSocketSession 不是线程安全的
                    session.sendMessage(new TextMessage(json));
                }
            } else {
                remove(session);
            }
        } catch (IOException e) {
            log.warn("推送失败，移除会话。sessionId={} err={}", session.getId(), e.getMessage());
            remove(session);
        }
    }

    /** 心跳响应 */
    public void sendPong(WebSocketSession session) {
        WsMessageVO pong = new WsMessageVO();
        pong.setPing("pong");
        try {
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(pong)));
        } catch (Exception e) {
            log.debug("发送 pong 失败：{}", e.getMessage());
        }
    }

    // ---------------- 心跳超时回收 ----------------

    /**
     * 回收 90 秒内没有收到任何帧的会话。
     *
     * <p><b>为什么必须有这一步：</b>客户端断网、进程被杀时 TCP 可能长时间不发 FIN，
     * 只靠 {@code afterConnectionClosed} 是收不到通知的。半开连接会一直留在会话表里，
     * 既占内存又导致"把消息推给死人"。这是 WebSocket 最容易漏掉的一环。
     *
     * @return 被回收的会话数
     */
    public int evictIdleSessions() {
        long now = System.currentTimeMillis();
        int evicted = 0;
        for (Set<WebSocketSession> set : sessions.values()) {
            for (WebSocketSession session : set) {
                Long last = lastActiveTime.get(session.getId());
                if (last == null) {
                    touch(session);
                    continue;
                }
                if (now - last > IDLE_TIMEOUT_MILLIS) {
                    try {
                        session.close(org.springframework.web.socket.CloseStatus.SESSION_NOT_RELIABLE);
                    } catch (Exception ignore) {
                        // 关闭失败也要移除，否则内存泄漏
                    }
                    remove(session);
                    evicted++;
                }
            }
        }
        return evicted;
    }

    /** 从会话属性里取 userId（握手阶段由拦截器写入） */
    private Long userIdOf(WebSocketSession session) {
        Object v = session.getAttributes().get(WsHandshakeInterceptor.ATTR_USER_ID);
        return v instanceof Long l ? l : null;
    }
}
