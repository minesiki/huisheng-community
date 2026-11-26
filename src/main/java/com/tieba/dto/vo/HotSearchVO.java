package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 热搜榜条目（docs/03 §3.10，UC83）。
 *
 * <p><b>字段名是 {@code searchCount} 而不是 {@code heat}</b>：
 * 榜单统计的是「近 24 小时的真实搜索次数」，前端 {@code Home.vue} 把它渲染成
 * 「N 次搜索」。早期实现用的是内容热度（heat），与前端契约和界面文案都不符，已改。
 */
@Data
@Schema(description = "热搜榜条目")
public class HotSearchVO {

    @Schema(description = "名次，从 1 开始（由服务端计算，前端直接显示即可）", example = "1")
    private Integer rank;

    @Schema(description = "热搜词", example = "算法")
    private String keyword;

    @Schema(description = "近 24 小时内的真实搜索次数", example = "12")
    private Integer searchCount;
}
