package com.tieba.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台新增（UC52）/ 编辑（UC53）用户。 */
@Data
public class UserSaveReq {

    @Pattern(regexp = "^[A-Za-z0-9_]{4,20}$", message = "用户名长度为 4-20 位，只能包含字母、数字、下划线")
    private String username;

    /** 仅新增时必填；编辑时留空表示不改密码 */
    @Size(min = 6, max = 20, message = "密码长度为 6-20 位")
    private String password;

    @Size(max = 20, message = "昵称最多 20 字")
    private String nickname;

    @Email(message = "邮箱格式不正确")
    @Size(max = 100, message = "邮箱最多 100 字符")
    private String email;

    /** user / admin */
    private String role;

    /** 1正常 0封禁 */
    @Min(value = 0, message = "状态取值 0/1")
    @Max(value = 1, message = "状态取值 0/1")
    private Integer status;
}
