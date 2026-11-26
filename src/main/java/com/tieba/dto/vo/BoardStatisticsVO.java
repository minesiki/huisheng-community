package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/** 吧内统计（docs/03 §4.2）。 */
@Data
@Schema(description = "吧内统计")
public class BoardStatisticsVO {

    private Integer postCount;
    private Integer memberCount;
    private Integer todayPostCount;

    @Schema(description = "近 7 日发帖趋势")
    private List<TrendItem> trend;

    /** 趋势点：日期 + 数量 */
    @Data
    @Schema(description = "趋势点")
    public static class TrendItem {
        @Schema(description = "yyyy-MM-dd")
        private String date;
        private Integer count;
    }
}
