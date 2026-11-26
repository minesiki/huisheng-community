package com.tieba.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link JwtUtil} 单元测试（技术项 T15）。
 *
 * <p>纯单元测试，不启动 Spring 容器，因此运行快且不依赖数据库。
 * 覆盖：正常签发与解析、载荷内容、篡改签名、过期、格式错误。
 */
class JwtUtilTest {

    private static final String SECRET =
            "unit-test-secret-key-must-be-long-enough-for-hs256-2026";

    private JwtUtil newJwtUtil(int expireDays) {
        // Jackson 3 的推荐构造方式；JsonMapper 是 ObjectMapper 的子类
        return new JwtUtil(JsonMapper.builder().build(), SECRET, expireDays);
    }

    @Test
    @DisplayName("签发的 token 能被正确解析，且载荷只含 userId/username/role")
    void generateAndParse() {
        JwtUtil jwt = newJwtUtil(7);
        String token = jwt.generate(42L, "zhangsan", "user");

        assertNotNull(token);
        assertEquals(3, token.split("\\.").length, "JWT 应为 header.payload.signature 三段");

        JwtUtil.Claims claims = jwt.parse(token);
        assertNotNull(claims);
        assertEquals(42L, claims.userId());
        assertEquals("zhangsan", claims.username());
        assertEquals("user", claims.role());
    }

    @Test
    @DisplayName("载荷里不含吧主身份（吧主必须实时查库，写进 token 会造成撤销后越权）")
    void payloadDoesNotContainBoardRole() {
        JwtUtil jwt = newJwtUtil(7);
        // 即使调用方想传 owner，也只会在 role 字段里体现全局角色
        String token = jwt.generate(1L, "moderator", "admin");
        JwtUtil.Claims claims = jwt.parse(token);
        assertNotNull(claims);
        assertEquals("admin", claims.role());
        assertNotEquals("owner", claims.role());
    }

    @Test
    @DisplayName("被篡改的签名解析失败")
    void tamperedSignatureRejected() {
        JwtUtil jwt = newJwtUtil(7);
        String token = jwt.generate(1L, "zhangsan", "user");

        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertNull(jwt.parse(tampered), "签名不匹配必须返回 null");
    }

    @Test
    @DisplayName("被篡改的载荷（把 role 改成 admin）解析失败")
    void tamperedPayloadRejected() {
        JwtUtil jwt = newJwtUtil(7);
        String token = jwt.generate(1L, "zhangsan", "user");
        String[] parts = token.split("\\.");

        String decoded = new String(java.util.Base64.getUrlDecoder().decode(parts[1]));
        String forgedPayload = decoded.replace("\"role\":\"user\"", "\"role\":\"admin\"");
        String forgedBody = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(forgedPayload.getBytes());

        String forged = parts[0] + "." + forgedBody + "." + parts[2];
        assertNull(jwt.parse(forged), "改载荷而不重签必须被拒绝");
    }

    @Test
    @DisplayName("已过期的 token 解析失败")
    void expiredTokenRejected() throws Exception {
        // expire-days 传 0，再用反射把有效期改成负数，模拟已过期
        JwtUtil jwt = newJwtUtil(0);
        var field = JwtUtil.class.getDeclaredField("expireMillis");
        field.setAccessible(true);
        field.set(jwt, -1000L);

        String token = jwt.generate(1L, "zhangsan", "user");
        assertNull(jwt.parse(token), "过期 token 必须返回 null");
    }

    @Test
    @DisplayName("空值、乱码、段数不对的 token 一律返回 null 而不是抛异常")
    void malformedTokenReturnsNull() {
        JwtUtil jwt = newJwtUtil(7);
        assertNull(jwt.parse(null));
        assertNull(jwt.parse(""));
        assertNull(jwt.parse("   "));
        assertNull(jwt.parse("only-one-part"));
        assertNull(jwt.parse("two.parts"));
        assertNull(jwt.parse("a.b.c.d"));
        assertNull(jwt.parse("!!!.@@@.###"));
    }
}
