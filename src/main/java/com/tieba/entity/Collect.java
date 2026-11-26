package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 帖子收藏表 tb_collect（docs/01 第 4.10 节）。取消收藏 = 物理删除。 */
@Data
public class Collect {

    private Long id;
    private Long postId;
    private Long userId;
    private LocalDateTime createTime;
}
