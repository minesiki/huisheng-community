package com.tieba.task;

import com.tieba.mapper.PostMapper;
import com.tieba.service.DashboardService;
import com.tieba.service.HotSearchService;
import com.tieba.util.RateLimitUtil;
import com.tieba.ws.WsSessionManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Set;

/**
 * 定时任务（技术项 T13 + WebSocket 心跳回收）。
 *
 * <p>四个任务：
 * <ol>
 *   <li><b>浏览量回写</b>：每 5 分钟把 Redis 增量批量写回 {@code tb_post.view_count}</li>
 *   <li><b>每日统计</b>：每天 00:10 汇总前一天数据写入 {@code tb_statistics}（供 UC82 看板）</li>
 *   <li><b>心跳超时回收</b>：每 30 秒清理 90 秒无任何帧的 WebSocket 会话，防止半开连接堆积</li>
 *   <li><b>热搜热度重算</b>：每 10 分钟按近 7 日真实内容重算 {@code tb_hot_search.heat}（UC83）</li>
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTasks {

    private final RateLimitUtil rateLimitUtil;
    private final PostMapper postMapper;
    private final DashboardService dashboardService;
    private final HotSearchService hotSearchService;
    private final WsSessionManager wsSessionManager;

    @Value("${tieba.redis.enabled:true}")
    private boolean redisEnabled;

    /**
     * 浏览量回写（docs/01 第 6.4 节）。
     *
     * <p>用 Lua 脚本原子"取值 + 清零"，因此最坏只丢失一个周期的增量，不会重复计数。
     */
    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT1M")
    public void flushViewCount() {
        if (!redisEnabled) {
            return;
        }
        Set<String> keys = rateLimitUtil.viewKeys();
        if (keys.isEmpty()) {
            return;
        }
        String prefix = rateLimitUtil.viewKeyPrefix();
        int flushed = 0;
        for (String key : keys) {
            try {
                Long postId = Long.valueOf(key.substring(prefix.length()));
                long delta = rateLimitUtil.popViewCount(postId);
                if (delta > 0) {
                    postMapper.addViewCount(postId, delta);
                    flushed++;
                }
            } catch (NumberFormatException e) {
                log.warn("浏览量 key 格式异常，跳过：{}", key);
            } catch (Exception e) {
                log.warn("浏览量回写失败，key={} err={}", key, e.getMessage());
            }
        }
        if (flushed > 0) {
            log.info("浏览量回写完成，共 {} 个帖子", flushed);
        }
    }

    /** 每日统计：每天 00:10 汇总"昨天"的数据（cron: 秒 分 时 日 月 周） */
    @Scheduled(cron = "0 10 0 * * ?")
    public void dailyStatistics() {
        try {
            LocalDate yesterday = LocalDate.now().minusDays(1);
            dashboardService.saveSnapshot(dashboardService.buildSnapshot(yesterday));
            log.info("每日统计写入完成：{}", yesterday);
        } catch (Exception e) {
            log.error("每日统计任务失败", e);
        }
    }

    /**
     * 心跳超时回收（docs/03 第 1.9 节）。
     *
     * <p>客户端断网时 TCP 可能长时间不发 FIN，只靠 afterConnectionClosed 收不到通知；
     * 没有这一步，半开连接会一直占着会话表，还会让推送"发给死人"。
     */
    @Scheduled(fixedDelayString = "PT30S", initialDelayString = "PT30S")
    public void evictIdleWebSockets() {
        int evicted = wsSessionManager.evictIdleSessions();
        if (evicted > 0) {
            log.info("回收了 {} 个心跳超时的 WebSocket 会话，当前在线用户数 {}",
                    evicted, wsSessionManager.onlineUserCount());
        }
    }

    /**
     * 清理过期搜索流水（UC83，技术项 T13）。
     *
     * <p>{@code tb_search_log} 是只增表，没人清理会无限膨胀。
     * 榜单只统计近 {@code tieba.hot-search.window-hours}（默认 24）小时，
     * 所以超过保留期（默认 7 天）的行已经没有用了。每天凌晨 3 点跑一次。
     */
    @Scheduled(cron = "0 0 3 * * ?")
    public void cleanupSearchLog() {
        try {
            int deleted = hotSearchService.cleanup();
            if (deleted > 0) {
                log.info("清理过期搜索流水 {} 行", deleted);
            }
        } catch (Exception e) {
            log.error("清理搜索流水失败", e);
        }
    }
}
