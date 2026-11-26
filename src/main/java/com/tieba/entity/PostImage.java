package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 帖子图片表 tb_post_image（docs/01 第 4.6 节）。
 *
 * <p>帖子逻辑删除时本表数据<b>保留</b>，这样"恢复帖子"（UC70）后图片仍在。因此本表没有 is_deleted。
 */
@Data
public class PostImage {

    private Long id;
    private Long postId;
    private String url;
    /** 展示顺序 */
    private Integer sort;
    private LocalDateTime createTime;
}
