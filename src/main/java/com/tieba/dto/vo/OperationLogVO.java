package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 操作日志（docs/03 §4.4）。 */
@Data
@Schema(description = "操作日志")
public class OperationLogVO {

    private String id;
    private String adminName;
    private String module;
    private String operation;
    private String requestUrl;
    private String httpMethod;
    private String ip;
    private Integer costTime;

    @Schema(description = "1成功 0失败")
    private Integer isSuccess;

    private String createTime;
}
