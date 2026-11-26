package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 举报（docs/03 §4.4）。 */
@Data
@Schema(description = "举报")
public class ReportVO {

    private String id;
    private String reporterName;

    @Schema(description = "1帖子 2回复")
    private Integer targetType;

    private String targetId;
    private String boardName;
    private String reason;

    @Schema(description = "0待处理 1举报成立 2已驳回")
    private Integer status;

    @Schema(description = "处理人昵称")
    private String handlerName;

    private String handleRemark;
    private String createTime;
}
