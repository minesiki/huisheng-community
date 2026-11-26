package com.tieba.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 举报帖子或回复（UC40）。 */
@Data
public class CreateReportReq {

    @NotNull(message = "请指定举报对象类型")
    @Min(value = 1, message = "举报对象类型取值 1帖子 2回复")
    @Max(value = 2, message = "举报对象类型取值 1帖子 2回复")
    private Integer targetType;

    @NotBlank(message = "请指定举报对象")
    private String targetId;

    @NotBlank(message = "请填写举报理由")
    @Size(max = 255, message = "举报理由最多 255 字")
    private String reason;
}
