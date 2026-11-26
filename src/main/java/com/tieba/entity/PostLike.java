package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 帖子点赞/踩表 tb_post_like（docs/01 第 4.8 节）。
 *
 * <p>点赞与踩互斥，共用一行；取消 = <b>物理删除</b>（唯一键 uk_post_user 不允许逻辑删除）。
 */
@Data
public class PostLike {

    private Long id;
    private Long postId;
    private Long userId;
    /** 1=点赞 2=踩 */
    private Integer type;
    private LocalDateTime createTime;
}
