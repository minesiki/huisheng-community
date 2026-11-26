package com.tieba.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 申请创建吧（UC20，见 docs/03 §3.6）。 */
@Data
public class CreateBoardApplyReq {

    @NotBlank(message = "请输入吧名")
    @Size(min = 2, max = 20, message = "吧名长度为 2-20 字")
    private String boardName;

    @Size(max = 255, message = "吧简介最多 255 字")
    private String boardDesc;

    @NotBlank(message = "请填写申请理由")
    @Size(min = 10, max = 500, message = "申请理由长度为 10-500 字")
    private String reason;
}
