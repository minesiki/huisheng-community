package com.tieba.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;

/**
 * 限流工具：发帖频率（技术项 T10）与接口限流（技术项 T09）。
 *
 * <p>基于 Redis 计数器的固定窗口实现。Redis 不可用时<b>降级为放行</b>并记警告——
 * 限流是保护性措施，不该因为缓存故障把正常业务打死。
 *
 * <p><b>★ 降级必须"快"（真实缺陷修复）：</b>只把超时调小还不够。限流在<b>每个接口请求</b>里都会被调用，
 * Redis 挂掉时如果每次都去等一次超时，页面会慢到不可用——实测过：`spring.data.redis.timeout`
 * 设 3000ms 时，每次 Redis 访问卡整 3 秒，`GET /posts/{id}`（调 2 次）就是 6 秒，一个页面点开要十几秒。
 * 因此这里加了<b>熔断</b>：某次调用失败后，在 {@link #CIRCUIT_OPEN_MILLIS} 毫秒内
 * <b>直接跳过 Redis</b>，请求立即走降级分支返回；期间若有一次成功则立刻解除熔断。
 * 熔断期间不再逐请求打警告日志（原来 Redis 一挂，日志会被刷屏）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitUtil {

    /** 熔断窗口：失败后多久内不再尝试 Redis */
    private static final long CIRCUIT_OPEN_MILLIS = 10_000L;

    /** 熔断截止时间戳（毫秒）；0 表示未熔断 */
    private volatile long circuitOpenUntil = 0L;

    private final StringRedisTemplate redis;

    @Value("${tieba.post.rate-limit-window-seconds:60}")
    private int postWindowSeconds;

    @Value("${tieba.post.rate-limit-max:5}")
    private int postMax;

    @Value("${tieba.redis.enabled:true}")
    private boolean redisEnabled;

    /** 是否应跳过 Redis：总开关关闭，或正在熔断中 */
    private boolean skipRedis() {
        return !redisEnabled || System.currentTimeMillis() < circuitOpenUntil;
    }

    /** 调用失败 → 打开熔断（只在首次失败时打日志，避免刷屏） */
    private synchronized void openCircuit(String where, Exception e) {
        long until = System.currentTimeMillis() + CIRCUIT_OPEN_MILLIS;
        if (until > circuitOpenUntil) {
            circuitOpenUntil = until;
            log.warn("Redis 不可用，本次降级并熔断 {} 秒（期间不再重试）。位置={} err={}",
                    CIRCUIT_OPEN_MILLIS / 1000, where, e.getMessage());
        }
    }

    /** 调用成功 → 解除熔断（用双重检查，正常路径上只有一次 volatile 读，无锁开销） */
    private void closeCircuit() {
        if (circuitOpenUntil != 0L) {
            synchronized (this) {
                if (circuitOpenUntil != 0L) {
                    circuitOpenUntil = 0L;
                    log.info("Redis 已恢复，解除熔断");
                }
            }
        }
    }

    /**
     * 固定窗口计数：窗口内超过阈值返回 false。
     *
     * <p>只在计数为 1（窗口第一次请求）时设置过期，避免每次刷新 TTL 导致窗口永不过期。
     */
    private boolean tryAcquire(String key, int max, int windowSeconds) {
        if (skipRedis()) {
            return true;
        }
        try {
            Long count = redis.opsForValue().increment(key);
            closeCircuit();
            if (count != null && count == 1L) {
                redis.expire(key, Duration.ofSeconds(windowSeconds));
            }
            return count == null || count <= max;
        } catch (Exception e) {
            openCircuit("限流 key=" + key, e);
            return true;
        }
    }

    /** 发帖频率限制（UC22 / UC26）：同一用户 60 秒内最多 5 次 */
    public boolean tryPost(Long userId) {
        return tryAcquire("limit:post:" + userId, postMax, postWindowSeconds);
    }

    /** 通用接口限流（T09）：按 IP + 路径，默认 60 秒 300 次（阈值放宽，避免影响正常测试） */
    public boolean tryApi(String ip, String path) {
        return tryAcquire("limit:api:" + ip + ":" + path, 300, 60);
    }

    // ---------------- 浏览量累加（docs/01 第 6.4 节） ----------------

    private static final String VIEW_KEY_PREFIX = "post:view:";

    /**
     * 原子地"取出增量并清零"。
     *
     * <p><b>为什么要用 Lua：</b>若分成 GET + SET 两步，进程在两步之间崩溃会重复计数，
     * 导致浏览量虚高（比少算更糟）。用脚本保证原子性后，最坏只丢失一个回写周期的增量。
     */
    private static final DefaultRedisScript<Long> POP_VIEW_SCRIPT = new DefaultRedisScript<>(
            "local cur = redis.call('GET', KEYS[1]) "
                    + "if cur then redis.call('SET', KEYS[1], 0) end "
                    + "return tonumber(cur) or 0",
            Long.class);

    /** 帖子被浏览一次：只打 Redis，不写库 */
    public void incrViewCount(Long postId) {
        if (skipRedis()) {
            return;
        }
        try {
            redis.opsForValue().increment(VIEW_KEY_PREFIX + postId);
            closeCircuit();
        } catch (Exception e) {
            openCircuit("浏览量累加 postId=" + postId, e);
        }
    }

    /** 取出并清零某个帖子的浏览量增量；Redis 不可用（或熔断中）返回 0 */
    public long popViewCount(Long postId) {
        if (skipRedis()) {
            return 0L;
        }
        try {
            Long delta = redis.execute(POP_VIEW_SCRIPT,
                    Collections.singletonList(VIEW_KEY_PREFIX + postId));
            closeCircuit();
            return delta == null ? 0L : delta;
        } catch (Exception e) {
            openCircuit("取浏览量 postId=" + postId, e);
            return 0L;
        }
    }

    /** 当前有浏览增量的帖子 ID 集合（定时任务回写用）；Redis 不可用（或熔断中）返回空集 */
    public java.util.Set<String> viewKeys() {
        if (skipRedis()) {
            return Collections.emptySet();
        }
        try {
            java.util.Set<String> keys = redis.keys(VIEW_KEY_PREFIX + "*");
            closeCircuit();
            return keys == null ? Collections.emptySet() : keys;
        } catch (Exception e) {
            openCircuit("扫描浏览量 key", e);
            return Collections.emptySet();
        }
    }

    public String viewKeyPrefix() {
        return VIEW_KEY_PREFIX;
    }
}
