package com.tieba.common;

/**
 * 当前登录用户上下文（ThreadLocal）。
 *
 * <p>由 {@code JwtInterceptor} 在请求开始时写入、请求结束后清理。
 *
 * <p><b>注意：</b>这里保存的 {@code role} 是<b>全局角色</b>（user / admin）。
 * <b>吧主身份不在其中</b>——吧主是"用户 × 吧"的关系，必须实时查 {@code tb_board_member} 判定，
 * 否则撤销吧主后旧 token 仍然有效，会产生越权漏洞（见 docs/00 第 1.2 节）。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    /** 登录用户的最小信息集 */
    public record LoginUser(Long userId, String username, String role) {
    }

    public static void set(Long userId, String username, String role) {
        HOLDER.set(new LoginUser(userId, username, role));
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    /** 取当前登录用户 ID；未登录返回 null（匿名接口可据此返回 0/1 之类的默认值） */
    public static Long getUserIdOrNull() {
        LoginUser u = HOLDER.get();
        return u == null ? null : u.userId();
    }

    /** 取当前登录用户 ID；未登录直接抛 401 */
    public static Long getUserId() {
        Long id = getUserIdOrNull();
        if (id == null) {
            throw ErrorCode.NOT_LOGIN.toException();
        }
        return id;
    }

    public static String getUsername() {
        LoginUser u = HOLDER.get();
        return u == null ? null : u.username();
    }

    public static String getRole() {
        LoginUser u = HOLDER.get();
        return u == null ? null : u.role();
    }

    public static boolean isLogin() {
        return HOLDER.get() != null;
    }

    public static boolean isAdmin() {
        LoginUser u = HOLDER.get();
        return u != null && "admin".equals(u.role());
    }

    public static void clear() {
        HOLDER.remove();
    }
}
