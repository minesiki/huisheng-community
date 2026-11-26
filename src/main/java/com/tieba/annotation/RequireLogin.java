package com.tieba.annotation;

import java.lang.annotation.*;

/**
 * 要求登录。
 *
 * <p>由 {@code JwtInterceptor} 处理：解析 token → 查库校验用户状态 → 写入 {@code UserContext}。
 * 未登录返回 HTTP 401 + code 10100。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireLogin {
}
