package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 通知（docs/03 §4.4）。 */
@Data
@Schema(description = "通知")
public class NotificationVO {

    private String id;

    @Schema(description = "1被回复 2被@ 3加精 4置顶 5吧公告 6举报处理结果 7建吧申请结果 8系统通知")
    private Integer type;

    private String title;
    private String content;

    @Schema(description = "触发者 ID；系统消息时为 null")
    private String senderId;

    @Schema(description = "触发者昵称；系统消息时为 null")
    private String senderName;

    @Schema(description = "跳转目标类型 1帖子 2回复 3吧 4建吧申请单；无跳转时为 null")
    private Integer targetType;

    @Schema(description = "跳转目标 ID；与 targetType 同时为 null 或同时有值")
    private String targetId;

    @Schema(description = "0未读 1已读")
    private Integer isRead;

    private String createTime;
}
