package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 举报表 tb_report（docs/01 第 4.12 节）。
 *
 * <p>{@code boardId} 冗余存储，便于吧主只筛出"本吧"的举报。
 * <b>注意 {@code status} 的 1 = 举报成立，与建吧申请的 1 = 已通过语义相反。</b>
 */
@Data
public class Report {

    private Long id;
    private Long reporterId;
    /** 1帖子 2回复 */
    private Integer targetType;
    private Long targetId;
    /** 冗余：被举报内容所属吧 */
    private Long boardId;
    private String reason;
    /** 0待处理 1举报成立 2已驳回 */
    private Integer status;
    private Long handlerId;
    private LocalDateTime handleTime;
    private String handleRemark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
