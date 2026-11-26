package com.tieba.util;

import tools.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JWT 工具（HS256，技术项 T04）。
 *
 * <p><b>为什么手写而不是引 jjwt：</b>HS256 只有"Base64URL 编码 + HMAC-SHA256 签名"两步，
 * 手写约 60 行、无第三方依赖，而且答辩时能完整讲清原理。
 *
 * <p><b>载荷只放</b> {@code userId} / {@code username} / {@code role}（全局角色）。
 * <b>绝不放吧主身份</b>——吧主是"用户 × 吧"的关系且可被撤销，写进 token 会导致撤销后旧 token 仍越权
 * （见 docs/00 第 1.2 节）。
 *
 * <p>并且拦截器每次请求都会回查数据库取最新 {@code role} 与 {@code status}，
 * 因此 token 里的 role 仅作参考，改角色/封禁立即生效。
 */
@Slf4j
@Component
public class JwtUtil {

    private static final String HEADER_JSON = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";

    /**
     * ★ 用注入的 ObjectMapper（Spring Boot 4 自动配置的是 Jackson 3 的
     * {@code tools.jackson.databind.ObjectMapper}），不要自己 new 一个 Jackson 2 的实例：
     * Jackson 2 只是被 springdoc 传递引入，不是 Boot 4 的默认实现。
     */
    private final ObjectMapper objectMapper;
    private final byte[] secretBytes;
    private final long expireMillis;

    public JwtUtil(ObjectMapper objectMapper,
                   @Value("${tieba.jwt.secret}") String secret,
                   @Value("${tieba.jwt.expire-days:7}") int expireDays) {
        this.objectMapper = objectMapper;
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.expireMillis = expireDays * 24L * 60 * 60 * 1000;
    }

    /** JWT 载荷（最小信息集） */
    public record Claims(Long userId, String username, String role) {
    }

    /** 生成 token */
    public String generate(Long userId, String username, String role) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("userId", userId);
            payload.put("username", username);
            payload.put("role", role);
            payload.put("iat", System.currentTimeMillis());
            payload.put("exp", System.currentTimeMillis() + expireMillis);

            String header = b64(HEADER_JSON.getBytes(StandardCharsets.UTF_8));
            String body = b64(objectMapper.writeValueAsBytes(payload));
            String signingInput = header + "." + body;
            return signingInput + "." + b64(sign(signingInput));
        } catch (Exception e) {
            throw new IllegalStateException("生成 JWT 失败", e);
        }
    }

    /**
     * 解析并校验 token。
     *
     * @return 校验通过返回载荷；格式错误、签名不符或已过期返回 {@code null}
     */
    @SuppressWarnings("unchecked")
    public Claims parse(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        try {
            String signingInput = parts[0] + "." + parts[1];
            byte[] expected = sign(signingInput);
            byte[] actual = Base64.getUrlDecoder().decode(parts[2]);
            // 常量时间比较，避免时序侧信道
            if (!MessageDigest.isEqual(expected, actual)) {
                return null;
            }
            Map<String, Object> payload = objectMapper.readValue(
                    Base64.getUrlDecoder().decode(parts[1]), Map.class);

            Object exp = payload.get("exp");
            if (exp == null || Long.parseLong(exp.toString()) < System.currentTimeMillis()) {
                return null;
            }
            return new Claims(
                    Long.valueOf(payload.get("userId").toString()),
                    (String) payload.get("username"),
                    (String) payload.get("role"));
        } catch (Exception e) {
            log.debug("JWT 解析失败：{}", e.getMessage());
            return null;
        }
    }

    private byte[] sign(String signingInput) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
        return mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
    }

    private static String b64(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
}
