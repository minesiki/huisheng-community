package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 建吧申请（docs/03 §4.2）。 */
@Data
@Schema(description = "建吧申请")
public class BoardApplyVO {

    private String id;
    private String boardName;
    private String boardDesc;
    private String reason;

    @Schema(description = "0待审核 1已通过 2已驳回")
    private Integer status;

    @Schema(description = "驳回原因，仅 status=2 时有值")
    private String rejectReason;

    @Schema(description = "审核通过后生成的吧 ID，仅 status=1 时有值")
    private String boardId;

    @Schema(description = "申请人昵称")
    private String applicantName;

    private String createTime;

    @Schema(description = "审核时间，未审核为 null")
    private String auditTime;
}
