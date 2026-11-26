package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 回复点赞/踩表 tb_reply_like（docs/01 第 4.9 节），结构同 tb_post_like。 */
@Data
public class ReplyLike {

    private Long id;
    private Long replyId;
    private Long userId;
    /** 1=点赞 2=踩 */
    private Integer type;
    private LocalDateTime createTime;
}
