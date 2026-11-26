package com.tieba.service;

import com.tieba.common.PageResult;
import com.tieba.dto.vo.DashboardVO;
import com.tieba.dto.vo.OperationLogVO;
import com.tieba.entity.Statistics;
import com.tieba.mapper.BoardMapper;
import com.tieba.mapper.OperationLogMapper;
import com.tieba.mapper.PostMapper;
import com.tieba.mapper.ReplyMapper;
import com.tieba.mapper.StatisticsMapper;
import com.tieba.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 操作日志查询（UC81）与数据看板（UC82）。
 *
 * <p><b>UC82 的关键：不要每次打开看板都全表 COUNT。</b>
 * 由定时任务每天凌晨写一行 {@code tb_statistics}，看板只查这张小表。
 * 当天数据尚未写入时，按 docs/02 UC82 注意事项列出的"兜底数据源"实时查询。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final StatisticsMapper statisticsMapper;
    private final UserMapper userMapper;
    private final BoardMapper boardMapper;
    private final PostMapper postMapper;
    private final ReplyMapper replyMapper;
    private final OperationLogMapper operationLogMapper;

    // ---------------- UC81 操作日志 ----------------

    public PageResult<OperationLogVO> logs(Long adminId, String module, Integer page, Integer size) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        String m = (module == null || module.isBlank()) ? null : module.trim();
        long total = operationLogMapper.countPage(adminId, m);
        List<OperationLogVO> records = total == 0
                ? List.of() : operationLogMapper.selectPage(adminId, m, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    // ---------------- UC82 数据看板 ----------------

    public DashboardVO dashboard() {
        DashboardVO vo = new DashboardVO();
        LocalDate today = LocalDate.now();

        // 累计值优先取统计表最新一行；没有则实时兜底
        Statistics latest = statisticsMapper.selectLatest();
        if (latest != null) {
            vo.setUserCount(latest.getUserCount());
            vo.setBoardCount(latest.getBoardCount());
            vo.setPostCount(latest.getPostCount());
            vo.setReplyCount(latest.getReplyCount());
        } else {
            vo.setUserCount(userMapper.countAll());
            vo.setBoardCount(boardMapper.countAll());
            vo.setPostCount(postMapper.countAll());
            vo.setReplyCount(replyMapper.countAll());
        }

        // 当日数据：优先取今天的统计行，没有则实时兜底
        Statistics todayStats = statisticsMapper.selectByDate(today);
        if (todayStats != null) {
            vo.setTodayNewUser(todayStats.getNewUserCount());
            vo.setTodayNewPost(todayStats.getNewPostCount());
            vo.setActiveUserCount(todayStats.getActiveUserCount());
        } else {
            LocalDateTime todayStart = today.atStartOfDay();
            vo.setTodayNewUser(userMapper.countNewSince(todayStart));
            vo.setTodayNewPost(postMapper.countNewSince(todayStart));
            vo.setActiveUserCount(countActiveUsers(todayStart));
        }

        // 趋势取最近 30 天；统计表按日期倒序取，前端画图前反转成正序
        List<DashboardVO.TrendItem> trend = statisticsMapper.selectTrend(30);
        List<DashboardVO.TrendItem> ordered = new ArrayList<>(trend);
        java.util.Collections.reverse(ordered);
        vo.setTrend(ordered);
        return vo;
    }

    /**
     * 当日活跃用户数：发帖用户 ∪ 回帖用户，去重计数。
     *
     * <p>对应 docs/02 UC82 注意事项里"两表各查一次后 UNION 再 COUNT(DISTINCT user_id)"的兜底口径。
     */
    private int countActiveUsers(LocalDateTime since) {
        Set<Long> actives = new LinkedHashSet<>();
        actives.addAll(postMapper.selectActiveUserIdsSince(since));
        actives.addAll(replyMapper.selectActiveUserIdsSince(since));
        return actives.size();
    }

    // ---------------- 供定时任务复用：生成某天的统计行 ----------------

    /**
     * 汇总某一天的统计快照。
     *
     * <p>累计值用实时 COUNT（一天只跑一次，可接受），当日新增用 {@code create_time >= 当天零点}。
     */
    public Statistics buildSnapshot(LocalDate date) {
        LocalDateTime dayStart = date.atStartOfDay();
        Statistics s = new Statistics();
        s.setStatDate(date);
        s.setUserCount(userMapper.countAll());
        s.setBoardCount(boardMapper.countAll());
        s.setPostCount(postMapper.countAll());
        s.setReplyCount(replyMapper.countAll());
        s.setNewUserCount(userMapper.countNewSince(dayStart));
        s.setNewPostCount(postMapper.countNewSince(dayStart));
        s.setNewReplyCount(replyMapper.countNewSince(dayStart));
        s.setActiveUserCount(countActiveUsers(dayStart));
        return s;
    }

    /** 写入或更新某天的统计行（供定时任务调用） */
    public void saveSnapshot(Statistics snapshot) {
        if (statisticsMapper.selectByDate(snapshot.getStatDate()) == null) {
            statisticsMapper.insert(snapshot);
        } else {
            statisticsMapper.update(snapshot);
        }
    }
}
