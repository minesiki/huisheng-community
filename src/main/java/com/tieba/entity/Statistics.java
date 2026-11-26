package com.tieba.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 每日统计表 tb_statistics（docs/01 第 4.16 节）。由定时任务每天凌晨写入一行。 */
@Data
public class Statistics {

    private Long id;
    private LocalDate statDate;
    private Integer userCount;
    private Integer boardCount;
    private Integer postCount;
    private Integer replyCount;
    private Integer newUserCount;
    private Integer newPostCount;
    private Integer newReplyCount;
    private Integer activeUserCount;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
