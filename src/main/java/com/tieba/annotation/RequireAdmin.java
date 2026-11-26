package com.tieba.annotation;

import java.lang.annotation.*;

/**
 * 要求全局管理员（{@code tb_user.role = 'admin'}）。
 *
 * <p>隐含要求登录。非管理员返回 HTTP 403 + code 10101。
 *
 * <p><b>注意：</b>本注解只校验<b>全局角色</b>。"吧主"不是全局角色，
 * 吧主校验必须由 Service 显式调用 {@code BoardOwnerChecker}（因为要带上 boardId 判定）。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireAdmin {
}
