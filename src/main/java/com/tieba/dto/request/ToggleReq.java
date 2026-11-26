package com.tieba.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 加精/取消加精（UC41·UC42）、置顶/取消置顶（UC43·UC44）的开关请求。
 *
 * <p><b>为什么有三个字段（前后端联调修正）：</b>
 * {@code docs/03} 第 2.3 节规定请求体是 {@code {"essence": true}} / {@code {"top": true}}，
 * 前端 {@code api.moderate()} 也正是这么发的（值为 0/1）；但早期实现只认通用的 {@code value}，
 * 导致两边字段名对不上——加精/置顶会静默失效。
 * 现在两种写法都接受，<b>以与操作同名的字段优先</b>。
 */
@Data
public class ToggleReq {

    @Schema(description = "加精接口专用：true=加精，false=取消加精", example = "true")
    private Boolean essence;

    @Schema(description = "置顶接口专用：true=置顶，false=取消置顶", example = "true")
    private Boolean top;

    @Schema(description = "通用写法，兼容旧版调用，与 essence/top 等价", example = "true")
    private Boolean value;

    /**
     * 取出本次操作要设置的值。
     *
     * @param kind {@code "essence"} 或 {@code "top"}
     * @return 要设置的值；三个字段都没传时返回 {@code null}，由调用方报参数错误
     */
    public Boolean resolve(String kind) {
        Boolean dedicated = "essence".equals(kind) ? this.essence : this.top;
        return dedicated != null ? dedicated : this.value;
    }
}
