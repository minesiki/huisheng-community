package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 数据看板（docs/03 §3.9）。
 *
 * <p>字段映射关系见 03 文档 3.9 节：{@code newUser} ↔ {@code tb_statistics.new_user_count} 等。
 */
@Data
@Schema(description = "数据看板")
public class DashboardVO {

    private Integer userCount;
    private Integer boardCount;
    private Integer postCount;
    private Integer replyCount;
    private Integer todayNewUser;
    private Integer todayNewPost;
    private Integer activeUserCount;

    @Schema(description = "最近 30 天趋势")
    private List<TrendItem> trend;

    /** 趋势点 */
    @Data
    @Schema(description = "趋势点")
    public static class TrendItem {
        @Schema(description = "yyyy-MM-dd")
        private String date;
        private Integer newUser;
        private Integer newPost;
        private Integer newReply;
    }
}
