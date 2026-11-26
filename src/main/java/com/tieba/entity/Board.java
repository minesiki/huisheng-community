package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 吧（板块）表 tb_board（docs/01 第 4.2 节）。 */
@Data
public class Board {

    private Long id;
    private String name;
    private String description;
    private String avatar;
    /** 吧公告，吧主维护 */
    private String notice;
    private Integer postCount;
    private Integer memberCount;
    /** 1正常 0关闭 */
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
