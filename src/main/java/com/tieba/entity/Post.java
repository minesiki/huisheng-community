package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 帖子表 tb_post（docs/01 第 4.5 节）。 */
@Data
public class Post {

    private Long id;
    private Long boardId;
    private Long userId;
    private String title;
    /** 数据库列 MEDIUMTEXT，应用层限制 1–10000 字（00 文档第 6 节） */
    private String content;
    /** 浏览量：Redis 累加，定时回写（01 第 6.4 节） */
    private Integer viewCount;
    private Integer likeCount;
    private Integer dislikeCount;
    /** 一级回复数，同时作为楼层号基数 */
    private Integer replyCount;
    private Integer collectCount;
    /** 置顶 0/1 */
    private Integer isTop;
    /** 加精 0/1 */
    private Integer isEssence;
    private LocalDateTime lastReplyTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    /** 逻辑删除；管理员"恢复帖子"即置回 0（UC70） */
    private Integer isDeleted;
}
