package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 回复表 tb_reply（docs/01 第 4.7 节）。
 *
 * <p><b>数据不变式：</b>{@code parentId} 只允许是 0 或一个<b>一级回复</b>的 ID，绝不会指向二级回复。
 * 前端若传入二级回复 ID，服务端自动上溯到其一级父级（见 01 第 4.7 节、03 第 3.5 节）。
 */
@Data
public class Reply {

    private Long id;
    private Long postId;
    private Long userId;
    /** 0=一级回复（占楼层）；>0=楼中楼，指向一级回复 ID */
    private Long parentId;
    /** 楼中楼里被回复/@ 的人 */
    private Long replyToUserId;
    /** 楼层号，仅一级回复有效；故意不叫 floor，避免与 MySQL FLOOR() 混淆 */
    private Integer floorNo;
    private String content;
    private Integer likeCount;
    private Integer dislikeCount;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
