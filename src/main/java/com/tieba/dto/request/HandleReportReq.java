package com.tieba.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 处理举报（吧主 UC48 / 管理员 UC75·UC76 共用）。 */
@Data
public class HandleReportReq {

    @Schema(description = "true=举报成立（同时逻辑删除被举报内容）；false=驳回")
    private Boolean accept;

    @Size(max = 255, message = "处理说明最多 255 字")
    private String remark;
}
