package com.tieba.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 发帖（UC22，见 docs/03 §3.4）。 */
@Data
public class CreatePostReq {

    @NotBlank(message = "请选择吧")
    private String boardId;

    @NotBlank(message = "请输入标题")
    @Size(max = 100, message = "标题最多 100 字")
    private String title;

    @NotBlank(message = "请输入正文")
    @Size(max = 10000, message = "正文最多 10000 字")
    private String content;

    @Size(max = 9, message = "最多上传 9 张图片")
    private List<String> imageUrls;
}
