package com.tieba.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 敏感词新增（UC78）/ 编辑（UC79）。 */
@Data
public class SensitiveWordReq {

    @NotBlank(message = "请输入敏感词")
    @Size(max = 50, message = "敏感词最多 50 字")
    private String word;
}
