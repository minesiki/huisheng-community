package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * WebSocket 推送的消息体（docs/02 §7.1.5、docs/03 §1.9）。
 *
 * <p>{@code type} 与 {@code tb_notification.type} 同值（1–8）；
 * ID 一律以字符串传输，系统消息时 {@code senderId} / {@code senderName} 为 null。
 */
@Data
@Schema(description = "WebSocket 推送消息")
public class WsMessageVO {

    @Schema(description = "通知类型 1–8")
    private Integer type;

    private String title;
    private String content;

    @Schema(description = "触发者 ID；系统消息为 null")
    private String senderId;

    @Schema(description = "触发者昵称；系统消息为 null")
    private String senderName;

    @Schema(description = "跳转目标类型 1帖子 2回复 3吧 4建吧申请单")
    private Integer targetType;

    private String targetId;

    @Schema(description = "通知记录 ID，前端可用于标记已读")
    private String notificationId;

    private String createTime;

    /** 心跳响应标记；普通通知为 null */
    @Schema(description = "心跳类型：ping / pong，普通通知为 null")
    private String ping;
}
