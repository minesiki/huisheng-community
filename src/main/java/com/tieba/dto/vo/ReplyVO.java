package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 回复（docs/03 §4.3）。 */
@Data
@Schema(description = "回复")
public class ReplyVO {

    private String id;
    private String postId;

    @Schema(description = "0/null 表示一级回复；非空表示楼中楼所属的一级回复 ID")
    private String parentId;

    @Schema(description = "楼层号；楼中楼为 null")
    private Integer floorNo;

    private String userId;
    private String userName;
    private String userAvatar;

    @Schema(description = "楼中楼中被回复的用户 ID")
    private String replyToUserId;

    @Schema(description = "楼中楼中被回复的用户昵称")
    private String replyToUserName;

    private String content;
    private Integer likeCount;

    @Schema(description = "当前用户是否已点赞 0/1；未登录恒为 0")
    private Integer liked;

    @Schema(description = "当前登录用户是否为该回复作者 0/1；未登录恒为 0")
    private Integer isOwner;

    private String createTime;

    /**
     * 所属帖子标题。
     *
     * <p><b>仅在"我的回复"（UC14）与后台回复列表（UC72）中返回</b>，
     * 用于让用户点回原帖；帖子详情内的回复列表不返回该字段。
     */
    @Schema(description = "所属帖子标题，仅我的回复/后台列表返回")
    private String postTitle;

    /**
     * 逻辑删除标记 0/1。
     *
     * <p><b>仅在后台回复列表（UC72）中返回</b>，其余场景为 null。
     */
    @Schema(description = "逻辑删除标记 0/1，仅后台列表返回")
    private Integer isDeleted;
}
