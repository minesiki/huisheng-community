package com.tieba.aspect;

import tools.jackson.databind.ObjectMapper;
import com.tieba.annotation.Log;
import com.tieba.common.UserContext;
import com.tieba.entity.OperationLog;
import com.tieba.mapper.OperationLogMapper;
import com.tieba.util.IpUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 操作日志切面（技术项 T11）。
 *
 * <p>拦截所有标注 {@link Log} 的方法，成功与失败都记录。
 *
 * <p><b>两个必须注意的点：</b>
 * <ol>
 *   <li>日志写入<b>不能影响业务</b>：整个记录过程包在 try/catch 里，任何异常只打警告。</li>
 *   <li>日志要在业务<b>之后</b>写，但若业务抛异常也必须留下记录（说明"谁尝试做了什么但失败了"），
 *       因此用 try/finally 结构而非只在正常返回时记录。</li>
 * </ol>
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class LogAspect {

    private final OperationLogMapper operationLogMapper;
    private final ObjectMapper objectMapper;

    @Around("@annotation(logAnnotation)")
    public Object around(ProceedingJoinPoint joinPoint, Log logAnnotation) throws Throwable {
        long start = System.currentTimeMillis();
        Object result = null;
        Throwable error = null;
        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable t) {
            error = t;
            throw t;
        } finally {
            try {
                saveLog(joinPoint, logAnnotation, System.currentTimeMillis() - start, error);
            } catch (Exception e) {
                log.warn("写入操作日志失败（不影响业务）：{}", e.getMessage());
            }
        }
    }

    private void saveLog(ProceedingJoinPoint joinPoint, Log logAnnotation,
                         long costTime, Throwable error) {
        OperationLog entity = new OperationLog();

        Long adminId = UserContext.getUserIdOrNull();
        // 未登录的操作（如登录失败）不记录，避免 admin_id 非空约束报错
        if (adminId == null) {
            return;
        }
        entity.setAdminId(adminId);
        entity.setAdminName(UserContext.getUsername());

        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        entity.setModule(resolveModule(logAnnotation, signature));
        entity.setOperation(logAnnotation.operation().isEmpty()
                ? signature.getMethod().getName()
                : logAnnotation.operation());

        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            HttpServletRequest request = attrs.getRequest();
            entity.setRequestUrl(request.getRequestURI());
            entity.setHttpMethod(request.getMethod());
            entity.setIp(IpUtil.resolve(request));
        }

        entity.setCostTime((int) costTime);
        entity.setIsSuccess(error == null ? 1 : 0);
        if (error != null) {
            entity.setErrorMsg(truncate(error.getMessage(), 500));
        }

        if (logAnnotation.saveParam()) {
            entity.setRequestParam(truncate(serializeArgs(joinPoint), 2000));
        }

        operationLogMapper.insert(entity);
    }

    private String resolveModule(Log logAnnotation, MethodSignature signature) {
        if (!logAnnotation.module().isEmpty()) {
            return logAnnotation.module();
        }
        // 退化为"控制器名去掉 Controller 后缀"，例如 AdminUserController -> AdminUser
        String simple = signature.getDeclaringType().getSimpleName();
        return simple.endsWith("Controller")
                ? simple.substring(0, simple.length() - "Controller".length())
                : simple;
    }

    /** 序列化入参用于审计；HttpServletRequest/Response 无法序列化，跳过 */
    private String serializeArgs(ProceedingJoinPoint joinPoint) {
        try {
            Object[] args = joinPoint.getArgs();
            if (args == null || args.length == 0) {
                return null;
            }
            Object[] safe = new Object[args.length];
            for (int i = 0; i < args.length; i++) {
                Object arg = args[i];
                if (arg instanceof HttpServletRequest || arg instanceof jakarta.servlet.http.HttpServletResponse) {
                    safe[i] = "[ignored]";
                } else {
                    safe[i] = arg;
                }
            }
            return objectMapper.writeValueAsString(safe);
        } catch (Exception e) {
            return "[序列化失败: " + e.getClass().getSimpleName() + "]";
        }
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
