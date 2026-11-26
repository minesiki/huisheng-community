package com.tieba.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 注册请求（UC07，字段见 docs/03 §3.1）。长度上限来自 docs/00 第 6 节。 */
@Data
public class RegisterReq {

    @NotBlank(message = "请输入用户名")
    @Size(min = 4, max = 20, message = "用户名长度为 4-20 位")
    @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "用户名只能包含字母、数字、下划线")
    private String username;

    @NotBlank(message = "请输入密码")
    @Size(min = 6, max = 20, message = "密码长度为 6-20 位")
    private String password;

    @NotBlank(message = "请再次输入密码")
    private String confirmPassword;

    @NotBlank(message = "请输入昵称")
    @Size(max = 20, message = "昵称最多 20 字")
    private String nickname;

    /** 选填：不填则跳过唯一性校验，库中存 NULL（多个 NULL 不冲突，见 03 §3.1） */
    @Email(message = "邮箱格式不正确")
    @Size(max = 100, message = "邮箱最多 100 字符")
    private String email;
}
