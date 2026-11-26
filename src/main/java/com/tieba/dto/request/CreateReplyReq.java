package com.tieba.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 发表回复（UC26 / UC27 / UC28 共用，见 docs/03 §3.5）。
 *
 * <p>{@code parentId} 必须是一级回复 ID；若传二级回复 ID，服务端自动上溯到其一级父级。
 */
@Data
public class CreateReplyReq {

    @NotBlank(message = "请输入回复内容")
    @Size(max = 1000, message = "回复内容最多 1000 字")
    private String content;

    /** null 或省略 = 一级回复（占楼层） */
    private String parentId;
}
