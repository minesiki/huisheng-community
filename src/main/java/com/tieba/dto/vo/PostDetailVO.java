package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/** 帖子详情（docs/03 §4.3）。 */
@Data
@Schema(description = "帖子详情")
public class PostDetailVO extends PostListVO {

    private String content;

    @Schema(description = "图片 URL 列表")
    private List<String> imageUrls;

    @Schema(description = "当前用户是否已收藏 0/1；未登录恒为 0")
    private Integer collected;

    @Schema(description = "当前用户是否已点赞 0/1；未登录恒为 0")
    private Integer liked;

    @Schema(description = "当前用户是否已踩 0/1；未登录恒为 0")
    private Integer disliked;
}
