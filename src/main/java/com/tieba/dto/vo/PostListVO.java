package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 帖子列表项（docs/03 §4.3）。 */
@Data
@Schema(description = "帖子列表项")
public class PostListVO {

    private String id;
    private String boardId;
    private String boardName;
    private String title;

    @Schema(description = "正文摘要（服务端截取，列表不返回全文）")
    private String summary;

    private String authorId;
    private String authorName;
    private String authorAvatar;
    private Integer viewCount;
    private Integer replyCount;
    private Integer likeCount;

    @Schema(description = "置顶 0/1")
    private Integer isTop;

    @Schema(description = "加精 0/1")
    private Integer isEssence;

    @Schema(description = "是否含图片 0/1")
    private Integer hasImage;

    private String lastReplyTime;
    private String createTime;

    /**
     * 逻辑删除标记 0/1。
     *
     * <p><b>仅在后台列表（UC67/UC68）中返回</b>，前台列表与详情恒为 null（因为查不到已删除的数据）。
     */
    @Schema(description = "逻辑删除标记 0/1，仅后台列表返回")
    private Integer isDeleted;
}
