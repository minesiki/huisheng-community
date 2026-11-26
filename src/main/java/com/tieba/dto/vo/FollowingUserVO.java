package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 「我关注的人」列表条目（docs/03 §3.11，UC86）。
 *
 * <p><b>为什么单独建一个 VO，而不是复用 UserProfileVO：</b>
 * 列表查询只取 5 列，若复用资料 VO，返回体里会带一堆**恒为 null 的字段**
 * （{@code birthday}、{@code experience}、{@code gender}、{@code postCount}、{@code userLevel}），
 * 既与 新增接口.md 约定的列表结构（恰好这 7 个字段）不符，
 * 也容易让调用方误以为"数据没查出来"。专用 VO 让响应形状与契约一致。
 */
@Data
@Schema(description = "我关注的人（列表条目）")
public class FollowingUserVO {

    private String id;
    private String username;
    private String nickname;

    @Schema(description = "头像 URL")
    private String avatar;

    private String signature;

    @Schema(description = "当前登录用户是否关注了 TA。本列表里恒为 1", example = "1")
    private Integer followed;

    @Schema(description = "TA 的关注者数量", example = "1")
    private Integer followerCount;

    @Schema(description = "TA 关注了多少人", example = "0")
    private Integer followingCount;
}