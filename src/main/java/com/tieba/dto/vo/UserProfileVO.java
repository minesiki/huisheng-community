package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 个人主页资料（docs/03 §4.1）。 */
@Data
@Schema(description = "用户资料")
public class UserProfileVO {

    private String id;
    private String username;
    private String nickname;

    @Schema(description = "头像 URL")
    private String avatar;

    @Schema(description = "性别 0未知 1男 2女")
    private Integer gender;

    @Schema(description = "生日 yyyy-MM-dd")
    private String birthday;

    private String signature;
    private Integer experience;
    private Integer userLevel;

    @Schema(description = "发帖总数")
    private Integer postCount;

    // ---- 人物关注（UC84–UC86，docs/EXTENSIONS.md 约定的追加字段）----

    @Schema(description = "当前查看者是否关注了 TA：0 否 / 1 是；**游客恒为 0**（与 PostDetailVO.liked 同规则）")
    private Integer followed;

    @Schema(description = "粉丝数：有多少人关注 TA")
    private Integer followerCount;

    @Schema(description = "关注数：TA 关注了多少人")
    private Integer followingCount;
}
