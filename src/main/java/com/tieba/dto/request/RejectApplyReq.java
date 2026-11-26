package com.tieba.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 驳回建吧申请（UC66）。 */
@Data
public class RejectApplyReq {

    @NotBlank(message = "请填写驳回原因")
    @Size(max = 255, message = "驳回原因最多 255 字")
    private String rejectReason;
}
