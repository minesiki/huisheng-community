package com.tieba.service;

import com.tieba.common.PageResult;
import com.tieba.dto.vo.HotSearchVO;
import com.tieba.entity.SearchLog;
import com.tieba.mapper.SearchLogMapper;
import com.tieba.util.SensitiveWordUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 热搜榜（UC83）。
 *
 * <p><b>榜单是怎么来的（v1.2 改为真实搜索计数）：</b>
 * <ol>
 *   <li>{@link #record} 在每次搜索成功、且是第 1 页时记一条流水（翻页不重复计数）</li>
 *   <li>同一关键词在同一用户 / 同一 IP 上去重窗口内只记一次，防止连点刷榜</li>
 *   <li>{@link #top} 按近 {@code window-hours}（默认 24）小时聚合，取搜索次数前 N</li>
 *   <li>过滤敏感词；SQL 里用 {@code EXISTS} 只保留有可见帖子匹配的词，
 *       否则用户点进去会看到空结果页</li>
 * </ol>
 *
 * <p><b>与旧实现的区别：</b>旧版维护一张 {@code tb_hot_search} 表、按"内容热度"
 * （近 7 日帖子/回复命中加权 + 人工基础权重）算，与前端界面上的「N 次搜索」文案对不上。
 * 现在榜单来自真实搜索行为，表也换成了只增的 {@code tb_search_log}。
 *
 * <p><b>冷启动注意：</b>站内既没有搜索、也没有匹配的帖子时，榜单就是空的——
 * 这是正确行为，不是故障。演示前先发一篇含关键词的帖子，再搜几次，榜单立刻出现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HotSearchService {

    /** 关键词长度上限，与 docs/00 的搜索词上限一致 */
    private static final int MAX_KEYWORD_LENGTH = 100;

    private final SearchLogMapper searchLogMapper;
    private final SensitiveWordUtil sensitiveWordUtil;

    /** 榜单统计窗口（小时） */
    @Value("${tieba.hot-search.window-hours:24}")
    private int windowHours;

    /** 同词同人 / 同 IP 的去重窗口（分钟） */
    @Value("${tieba.hot-search.dedup-minutes:5}")
    private int dedupMinutes;

    /** 榜单默认条数 */
    @Value("${tieba.hot-search.top-limit:10}")
    private int topLimit;

    /** 搜索流水保留天数，超过由定时任务清理 */
    @Value("${tieba.hot-search.retain-days:7}")
    private int retainDays;

    /**
     * 是否只保留"有可见帖子匹配"的关键词。
     *
     * <p>契约（docs/EXTENSIONS.md）建议开启，避免用户点进热搜词看到空结果页。
     * 但本项目**冷启动时库内 0 帖子**，开启会把榜单整个过滤空——
     * 于是默认关闭，保证演示数据能直接看到；要严格按契约走就设为 true。
     */
    @Value("${tieba.hot-search.require-visible-posts:false}")
    private boolean requireVisiblePosts;

    // ---------------- 记账 ----------------

    /**
     * 记一次有效搜索。由 {@code PostService.search} 在搜索成功后调用。
     *
     * <p><b>这里绝不能让异常冒出去</b>：记账失败不能导致用户的搜索失败，
     * 所以内部 try/catch 并把问题留在日志里。
     *
     * @param keyword 原始关键词（内部会去首尾空格）
     * @param userId  登录用户 ID；游客传 null，此时按 IP 去重
     * @param ip      来源 IP（游客去重用）
     */
    public void record(String keyword, Long userId, String ip) {
        if (keyword == null) {
            return;
        }
        String kw = keyword.trim();
        if (kw.isEmpty() || kw.length() > MAX_KEYWORD_LENGTH) {
            return;
        }
        if (sensitiveWordUtil.contains(kw)) {
            return;   // 敏感词不入榜，连流水都不记
        }
        try {
            LocalDateTime since = LocalDateTime.now().minusMinutes(dedupMinutes);
            boolean duplicated = (userId != null)
                    ? searchLogMapper.countByUserSince(kw, userId, since) > 0
                    : searchLogMapper.countByIpSince(kw, ip, since) > 0;
            if (duplicated) {
                return;
            }
            SearchLog row = new SearchLog();
            row.setKeyword(kw);
            row.setUserId(userId);
            row.setIp(ip);
            searchLogMapper.insert(row);
        } catch (Exception e) {
            log.warn("记录搜索流水失败（不影响搜索本身）：{}", e.getMessage());
        }
    }

    // ---------------- 榜单 ----------------

    /**
     * 热搜榜。
     *
     * <p>{@code rank} 由服务端计算（从 1 开始），前端直接显示即可，不要自己数序号。
     *
     * @param limit 条数；为空取配置默认值，超过 {@link PageResult#MAX_SIZE} 按上限截断
     */
    public List<HotSearchVO> top(Integer limit) {
        int n = (limit == null || limit < 1) ? topLimit : Math.min(limit, PageResult.MAX_SIZE);
        LocalDateTime since = LocalDateTime.now().minusHours(windowHours);
        // 多取一些：敏感词会在下面被过滤掉，留出余量才能填满 n 条
        List<HotSearchVO> rows = searchLogMapper.selectHotKeywords(since, n * 3, requireVisiblePosts);

        List<HotSearchVO> result = new ArrayList<>(n);
        int rank = 1;
        for (HotSearchVO row : rows) {
            if (result.size() >= n) {
                break;
            }
            String kw = row.getKeyword();
            if (kw == null || kw.isBlank() || sensitiveWordUtil.contains(kw)) {
                continue;
            }
            row.setRank(rank++);
            result.add(row);
        }
        return result;
    }

    // ---------------- 清理 ----------------

    /**
     * 清理过期搜索流水（技术项 T13）。
     *
     * <p>只增表必须有人清理，否则跑久了会无限膨胀。
     *
     * @return 删除行数
     */
    @Transactional(rollbackFor = Exception.class)
    public int cleanup() {
        return searchLogMapper.deleteBefore(LocalDateTime.now().minusDays(retainDays));
    }
}
