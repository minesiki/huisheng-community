package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 登录成功返回（docs/03 §4.1）。 */
@Data
@Schema(description = "登录结果")
public class LoginVO {

    @Schema(description = "JWT，有效期 7 天")
    private String token;

    @Schema(description = "用户 ID（字符串，避免 JS 精度丢失）")
    private String userId;

    private String username;
    private String nickname;

    @Schema(description = "头像 URL，可能为 null")
    private String avatar;

    @Schema(description = "全局角色，取值只有 user / admin，不含 owner", example = "user")
    private String role;
}
