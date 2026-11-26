package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 吧成员表 tb_board_member（docs/01 第 4.3 节）。
 *
 * <p>一张表同时承载「关注关系」与「吧主身份」：{@code role = 'owner'} 的那一行即该吧吧主。
 * 取消关注是<b>物理删除</b>本行（见 00 文档第 8 节）。
 */
@Data
public class BoardMember {

    private Long id;
    private Long boardId;
    private Long userId;
    /** owner=吧主 / member=普通成员 */
    private String role;
    private LocalDateTime createTime;
}
