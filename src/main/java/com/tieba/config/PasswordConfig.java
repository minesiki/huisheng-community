package com.tieba.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码加密配置。
 *
 * <p>用 BCrypt（自带随机盐、可调强度），密文固定 60 字符，对应
 * {@code tb_user.password VARCHAR(100)}。
 *
 * <p><b>绝不存明文</b>：注册、改密码、管理员重置密码三处都必须走这个 Bean。
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        // 默认强度 10；课程项目够用，调高会明显增加每次登录耗时
        return new BCryptPasswordEncoder();
    }
}
