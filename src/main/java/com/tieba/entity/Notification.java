package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 消息通知表 tb_notification（docs/01 第 4.11 节）—— WebSocket 关键表。
 *
 * <p><b>核心机制：先落库、再推送。</b>推送失败或用户离线都不会丢消息，
 * 重连后按 {@code isRead = 0} 拉取未读即可补全（见 01 第 6.3 节）。
 * 本表不做删除，只做已读标记，因此没有 is_deleted。
 */
@Data
public class Notification {

    private Long id;
    /** 接收者 */
    private Long userId;
    /** 触发者；NULL 表示系统消息 */
    private Long senderId;
    /** 1被回复 2被@ 3加精 4置顶 5吧公告 6举报处理结果 7建吧申请结果 8系统通知 */
    private Integer type;
    private String title;
    private String content;
    /** 1帖子 2回复 3吧 4建吧申请单 */
    private Integer targetType;
    private Long targetId;
    /** 0未读 1已读 */
    private Integer isRead;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
