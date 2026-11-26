package com.tieba.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** 获取客户端 IP，供操作日志与接口限流使用。 */
public final class IpUtil {

    private IpUtil() {
    }

    /** 取当前请求的客户端 IP；非 Web 线程返回 "unknown" */
    public static String currentIp() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return "unknown";
        }
        return resolve(attrs.getRequest());
    }

    /**
     * 依次尝试常见反向代理头，最后回落到 {@code remoteAddr}。
     *
     * <p>注意：这些头可被客户端伪造，仅用于限流与日志展示，<b>不能作为安全依据</b>。
     */
    public static String resolve(HttpServletRequest request) {
        for (String header : new String[]{"X-Forwarded-For", "X-Real-IP", "Proxy-Client-IP"}) {
            String value = request.getHeader(header);
            if (value != null && !value.isBlank() && !"unknown".equalsIgnoreCase(value)) {
                int comma = value.indexOf(',');
                return comma > 0 ? value.substring(0, comma).trim() : value.trim();
            }
        }
        String addr = request.getRemoteAddr();
        // 本机访问时统一成 IPv4 回环，避免 0:0:0:0:0:0:0:1 与 127.0.0.1 被当成两个来源
        return "0:0:0:0:0:0:0:1".equals(addr) ? "127.0.0.1" : addr;
    }
}
