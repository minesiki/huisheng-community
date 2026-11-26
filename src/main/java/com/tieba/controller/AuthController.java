package com.tieba.controller;

import com.tieba.annotation.Log;
import com.tieba.common.Result;
import com.tieba.dto.request.LoginReq;
import com.tieba.dto.request.RegisterReq;
import com.tieba.dto.vo.LoginVO;
import com.tieba.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 注册与登录（UC07、UC08），公开接口。 */
@Tag(name = "01 认证", description = "注册、登录（公开接口）")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "注册账号（UC07）", description = "用户名 4-20 位；email 选填，不填不校验唯一性")
    @PostMapping("/register")
    public Result<Void> register(@Valid @RequestBody RegisterReq req) {
        authService.register(req);
        return Result.ok();
    }

    @Operation(summary = "登录（UC08）", description = "返回 JWT，有效期 7 天；被封禁账号返回 403/10102")
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginReq req) {
        return Result.ok(authService.login(req));
    }
}
