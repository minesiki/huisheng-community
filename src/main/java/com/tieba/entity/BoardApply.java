package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 建吧申请表 tb_board_apply（docs/01 第 4.4 节）。
 *
 * <p>流程：普通用户提交（UC20）→ 管理员审核（UC64/UC65/UC66）。
 * 通过后在一个事务内建吧 + 申请人写入 tb_board_member(role='owner')。
 *
 * <p>注意 {@code status} 与 tb_report.status 的 1 含义相反（见 01 第 4.4 节警告）。
 */
@Data
public class BoardApply {

    private Long id;
    private Long applicantId;
    private String boardName;
    private String boardDesc;
    private String reason;
    /** 0待审核 1已通过 2已驳回 */
    private Integer status;
    /** 审核通过后生成的吧 ID */
    private Long boardId;
    private Long auditAdminId;
    private LocalDateTime auditTime;
    private String rejectReason;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
