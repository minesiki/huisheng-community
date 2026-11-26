package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 后台用户列表项（docs/03 §4.1）。 */
@Data
@Schema(description = "后台用户信息")
public class UserAdminVO {

    private String id;
    private String username;
    private String nickname;
    private String email;

    @Schema(description = "全局角色 user / admin")
    private String role;

    @Schema(description = "1正常 0封禁")
    private Integer status;

    private Integer experience;

    @Schema(description = "注册时间 yyyy-MM-dd HH:mm:ss")
    private String createTime;
}
