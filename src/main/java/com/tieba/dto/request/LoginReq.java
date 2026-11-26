package com.tieba.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 登录请求（UC08）。 */
@Data
public class LoginReq {

    @NotBlank(message = "请输入用户名")
    private String username;

    @NotBlank(message = "请输入密码")
    private String password;
}
