package com.tieba.service;

import com.tieba.common.PageResult;
import com.tieba.common.constant.Constants;
import com.tieba.dto.vo.NotificationVO;
import com.tieba.dto.vo.WsMessageVO;
import com.tieba.entity.Notification;
import com.tieba.entity.User;
import com.tieba.mapper.NotificationMapper;
import com.tieba.mapper.UserMapper;
import com.tieba.ws.WsSessionManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 通知服务（UC36–UC39 + WebSocket 推送，技术项 T16）。
 *
 * <p><b>核心机制：先落库、再推送。</b>
 *
 * <pre>
 * 业务事务内 → INSERT tb_notification（保证不丢）
 *           → 事务提交后（afterCommit）→ WebSocket 推送给该用户在线会话
 *           → 推送失败 / 用户离线 → 什么都不用做，消息已在库里
 * </pre>
 *
 * <p>由此可得两个结论：
 * <ol>
 *   <li><b>落库失败不会推送</b>——异常导致事务回滚，afterCommit 根本不触发。</li>
 *   <li><b>WebSocket 断线不丢消息</b>——权威副本在数据库，重连后拉未读即可补全。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final NotificationMapper notificationMapper;
    private final UserMapper userMapper;
    private final WsSessionManager wsSessionManager;

    /**
     * 落库 + 事务提交后推送。
     *
     * <p>必须在业务事务内调用（例如发帖、回复、审核通过的事务里）。
     *
     * @param userId     接收者
     * @param senderId   触发者；系统消息传 null
     * @param type       通知类型 1–8，取值见 docs/00 第 2 节
     * @param title      标题
     * @param content    正文
     * @param targetType 跳转目标类型，可为 null
     * @param targetId   跳转目标 ID，可为 null
     */
    public void saveAndPush(Long userId, Long senderId, int type, String title, String content,
                            Integer targetType, Long targetId) {
        if (userId == null) {
            return;
        }
        // 自己操作自己不必通知
        if (userId.equals(senderId)) {
            return;
        }

        Notification n = new Notification();
        n.setUserId(userId);
        n.setSenderId(senderId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setTargetType(targetType);
        n.setTargetId(targetId);
        n.setIsRead(Constants.Bool.FALSE);
        notificationMapper.insert(n);   // ① 先落库

        pushAfterCommit(userId, n);     // ② 再安排推送
    }

    /** 事务提交后才推送；不在事务中（如定时任务）则立即推送 */
    private void pushAfterCommit(Long userId, Notification n) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    doPush(userId, n);
                }
            });
        } else {
            doPush(userId, n);
        }
    }

    /**
     * 真正推送。
     *
     * <p><b>必须吞掉所有异常</b>：事务已经提交，若把异常抛出去只会让调用方以为业务失败。
     * 推送失败不影响正确性——消息已在库里。
     */
    private void doPush(Long userId, Notification n) {
        try {
            WsMessageVO msg = new WsMessageVO();
            msg.setType(n.getType());
            msg.setTitle(n.getTitle());
            msg.setContent(n.getContent());
            msg.setNotificationId(String.valueOf(n.getId()));
            msg.setTargetType(n.getTargetType());
            msg.setTargetId(n.getTargetId() == null ? null : String.valueOf(n.getTargetId()));
            msg.setCreateTime(LocalDateTime.now().format(TIME_FORMAT));

            if (n.getSenderId() != null) {
                msg.setSenderId(String.valueOf(n.getSenderId()));
                User sender = userMapper.selectById(n.getSenderId());
                msg.setSenderName(sender == null ? null : sender.getNickname());
            }
            wsSessionManager.push(userId, msg);
        } catch (Exception e) {
            log.warn("WebSocket 推送失败，通知已落库，用户重连后可补全。notificationId={}",
                    n.getId(), e);
        }
    }

    // ---------------- 查询与已读（UC36–UC39） ----------------

    public PageResult<NotificationVO> page(Long userId, Integer page, Integer size) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = notificationMapper.countPage(userId);
        List<NotificationVO> records = total == 0
                ? List.of()
                : notificationMapper.selectPage(userId, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    /** 未读数（UC37）：导航栏角标 */
    public int unreadCount(Long userId) {
        return notificationMapper.countUnread(userId);
    }

    /** 标记单条已读（UC38）；通知不存在或不属于本人时抛 403 */
    public void markRead(Long userId, Long notificationId) {
        Notification n = notificationMapper.selectById(notificationId);
        if (n == null) {
            throw com.tieba.common.ErrorCode.NOT_FOUND.toException("通知不存在");
        }
        if (!userId.equals(n.getUserId())) {
            throw com.tieba.common.ErrorCode.NO_PERMISSION.toException();
        }
        notificationMapper.markRead(notificationId, userId);
    }

    /** 全部标记已读（UC39） */
    public int markAllRead(Long userId) {
        return notificationMapper.markAllRead(userId);
    }
}
