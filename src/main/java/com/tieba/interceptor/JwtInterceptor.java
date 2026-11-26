package com.tieba.interceptor;

import com.tieba.annotation.RequireAdmin;
import com.tieba.annotation.RequireLogin;
import com.tieba.common.ErrorCode;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.entity.User;
import com.tieba.mapper.UserMapper;
import com.tieba.util.IpUtil;
import com.tieba.util.JwtUtil;
import com.tieba.util.RateLimitUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Objects;

/**
 * JWT 鉴权拦截器（技术项 T04）。
 *
 * <p><b>三个设计要点：</b>
 * <ol>
 *   <li><b>每次请求都回查数据库</b>取最新的 {@code role} 与 {@code status}，而不是信任 token 里的值。
 *       这样管理员改角色、封禁用户能<b>立即生效</b>，不需要用户重新登录。</li>
 *   <li><b>不做吧主校验</b>。吧主是"用户 × 吧"的关系，必须带 boardId，由 Service 调用
 *       {@code BoardOwnerChecker} 判定（见该类注释）。</li>
 *   <li>顺手做接口限流（T09），阈值放宽，避免影响正常测试。</li>
 * </ol>
 *
 * <p>抛出的 {@code BizException} 会被 {@code GlobalExceptionHandler} 转成对应 HTTP 状态码，
 * 因为 DispatcherServlet 的 preHandle 异常同样会走 HandlerExceptionResolver 链。
 */
@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;
    private final RateLimitUtil rateLimitUtil;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 每个请求开始先清空，避免线程复用导致的身份串号
        UserContext.clear();

        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;   // 静态资源、错误页等
        }

        // 1. 接口限流（T09）
        if (!rateLimitUtil.tryApi(IpUtil.resolve(request), request.getRequestURI())) {
            throw ErrorCode.TOO_MANY_REQUESTS.toException();
        }

        // 2. 解析 token 并回查用户
        String token = extractToken(request);
        if (token != null) {
            JwtUtil.Claims claims = jwtUtil.parse(token);
            if (claims != null) {
                User user = userMapper.selectById(claims.userId());
                if (user != null && Objects.equals(user.getStatus(), Constants.UserStatus.NORMAL)) {
                    // 用数据库里的最新 role，而不是 token 里的
                    UserContext.set(user.getId(), user.getUsername(), user.getRole());
                }
            }
        }

        // 3. 注解声明的权限要求（方法级优先，其次看类级——后台控制器统一在类上标注）
        boolean needLogin = hasAnnotation(handlerMethod, RequireLogin.class)
                || hasAnnotation(handlerMethod, RequireAdmin.class);
        if (needLogin && !UserContext.isLogin()) {
            throw ErrorCode.NOT_LOGIN.toException();
        }
        if (hasAnnotation(handlerMethod, RequireAdmin.class) && !UserContext.isAdmin()) {
            throw ErrorCode.NO_PERMISSION.toException();
        }
        // ★ 必须返回 true 才会继续执行 Controller！
        //   返回 false 会中止请求链，且这里是"校验通过"的情况——没有写任何响应内容，
        //   于是 Spring MVC 会返回一个空的 200（Content-Length: 0，无 Content-Type），
        //   表现就是"接口能通但没有任何数据"。这是一个曾在部署时踩到过的真实 bug。
        return true;
    }

    /** 方法上没有就再看声明类上有没有 */
    private boolean hasAnnotation(HandlerMethod handlerMethod, Class<? extends java.lang.annotation.Annotation> type) {
        if (handlerMethod.getMethodAnnotation(type) != null) {
            return true;
        }
        return org.springframework.core.annotation.AnnotationUtils
                .findAnnotation(handlerMethod.getBeanType(), type) != null;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
    }

    /** 从 Authorization 头取 Bearer token */
    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || header.isBlank()) {
            return null;
        }
        return header.startsWith(BEARER_PREFIX)
                ? header.substring(BEARER_PREFIX.length()).trim()
                : header.trim();
    }
}
