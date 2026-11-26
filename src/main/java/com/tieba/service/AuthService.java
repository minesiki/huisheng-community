package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.constant.Constants;
import com.tieba.dto.request.LoginReq;
import com.tieba.dto.request.RegisterReq;
import com.tieba.dto.vo.LoginVO;
import com.tieba.entity.User;
import com.tieba.mapper.UserMapper;
import com.tieba.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * 注册与登录（UC07 / UC08）。
 *
 * <p>实现严格对照 docs/02 第 5 节的用例规约。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    /**
     * UC07 注册账号。
     *
     * <p>主流程：校验参数 → 校验用户名/邮箱唯一 → BCrypt 加密 → 写库。
     * 备选流：2b 两次密码不一致、3a 用户名已存在、3b 邮箱已存在。
     */
    @Transactional(rollbackFor = Exception.class)
    public void register(RegisterReq req) {
        // 备选流 2b：两次密码不一致
        if (!req.getPassword().equals(req.getConfirmPassword())) {
            throw ErrorCode.PARAM_INVALID.toException("两次输入的密码不一致");
        }
        // 备选流 3a：用户名已存在
        if (userMapper.countByUsername(req.getUsername(), null) > 0) {
            throw ErrorCode.USERNAME_EXISTS.toException();
        }
        // 备选流 3b：邮箱已存在（仅当填了非空邮箱时才可能触发，见 docs/03 §3.1）
        String email = normalizeEmail(req.getEmail());
        if (email != null && userMapper.countByEmail(email, null) > 0) {
            throw ErrorCode.EMAIL_EXISTS.toException();
        }

        User user = new User();
        user.setUsername(req.getUsername());
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setNickname(req.getNickname());
        user.setEmail(email);
        user.setGender(0);
        user.setRole(Constants.Role.USER);
        user.setStatus(Constants.UserStatus.NORMAL);
        user.setExperience(0);
        user.setUserLevel(1);
        userMapper.insert(user);

        log.info("新用户注册成功：id={} username={}", user.getId(), user.getUsername());
    }

    /**
     * UC08 登录。
     *
     * <p>校验顺序必须是"存在 → 未删除 → 未封禁 → 密码"：
     * 封禁提示要在密码校验之前，否则封禁用户输错密码时会拿到"密码错误"，提示混乱。
     */
    public LoginVO login(LoginReq req) {
        User user = userMapper.selectByUsername(req.getUsername());
        // 备选流 2a：用户不存在 / 密码错误，统一提示，防止用户名枚举
        if (user == null) {
            throw ErrorCode.LOGIN_FAILED.toException();
        }
        // 备选流 4a：账号被封禁（在密码校验之前判断）
        if (Objects.equals(user.getStatus(), Constants.UserStatus.BANNED)) {
            throw ErrorCode.USER_BANNED.toException();
        }
        // 备选流 5a：密码错误
        if (!passwordEncoder.matches(req.getPassword(), user.getPassword())) {
            throw ErrorCode.LOGIN_FAILED.toException();
        }

        String token = jwtUtil.generate(user.getId(), user.getUsername(), user.getRole());

        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setUserId(String.valueOf(user.getId()));
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setRole(user.getRole());
        return vo;
    }

    /** 空字符串按"未填写"处理，统一存 NULL（MySQL 唯一索引允许多行 NULL） */
    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim();
    }
}
