package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.dto.request.BoardSaveReq;
import com.tieba.dto.vo.BoardStatisticsVO;
import com.tieba.dto.vo.BoardVO;
import com.tieba.entity.Board;
import com.tieba.mapper.BoardMapper;
import com.tieba.mapper.BoardMemberMapper;
import com.tieba.mapper.PostMapper;
import com.tieba.util.BoardOwnerChecker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 吧浏览、关注与吧主维护（UC01、UC02、UC18、UC19、UC46、UC47、UC49）。
 *
 * <p>吧主的三个用例（UC46/UC47/UC49）都必须先调 {@link BoardOwnerChecker#check}，
 * 并且校验的是"<b>这个吧</b>的吧主"而不是"是不是某个吧的吧主"。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BoardService {

    private final BoardMapper boardMapper;
    private final BoardMemberMapper boardMemberMapper;
    private final PostMapper postMapper;
    private final BoardOwnerChecker boardOwnerChecker;

    // ---------------- UC01 浏览吧列表 ----------------

    /**
     * UC01 浏览吧列表 / 搜索兴趣吧。
     *
     * @param sort    hot（按成员数，默认）/ name（按吧名）
     * @param keyword 可选，按吧名或简介模糊匹配
     *                <p><b>刻意不记录搜索日志</b>：热搜榜只统计帖子搜索，
     *                搜吧不进榜（产品要求），所以这里不调用 HotSearchService。
     */
    public PageResult<BoardVO> page(String sort, String keyword, Integer page, Integer size) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        // 关键词去首尾空格；空白等于不筛选；限长避免构造超长 LIKE
        String kw = keyword == null ? null : keyword.trim();
        if (kw != null && kw.isEmpty()) {
            kw = null;
        }
        if (kw != null && kw.length() > 50) {
            kw = kw.substring(0, 50);
        }
        // 未登录时 userId 为 null，SQL 中 LEFT JOIN 自然得到 followed=0 / currentUserRole=null
        Long userId = UserContext.getUserIdOrNull();
        long total = boardMapper.countPage(kw);
        List<BoardVO> records = total == 0
                ? List.of() : boardMapper.selectPage(sort, kw, PageResult.offset(p, s), s, userId);
        return PageResult.of(total, p, s, records);
    }

    // ---------------- UC02 查看吧详情 ----------------

    public BoardVO detail(Long boardId) {
        BoardVO vo = boardMapper.selectDetail(boardId, UserContext.getUserIdOrNull());
        if (vo == null) {
            throw ErrorCode.NOT_FOUND.toException("该吧不存在");
        }
        return vo;
    }

    // ---------------- UC18 / UC19 关注与取消关注 ----------------

    /**
     * 关注吧。
     *
     * <p>幂等：已关注时 {@code INSERT ... ON DUPLICATE KEY UPDATE} 不改变行，
     * 但影响行数为 0，据此避免重复累加 member_count。
     */
    @Transactional(rollbackFor = Exception.class)
    public void follow(Long boardId) {
        requireBoard(boardId);
        Long userId = UserContext.getUserId();

        int affected = boardMemberMapper.insertMemberIgnoreDup(boardId, userId);
        if (affected > 0) {
            boardMapper.incrMemberCount(boardId, 1);
        }
    }

    /** 取消关注：吧主不允许取消关注自己管理的吧（docs/02 UC19 异常流） */
    @Transactional(rollbackFor = Exception.class)
    public void unfollow(Long boardId) {
        Long userId = UserContext.getUserId();
        String role = boardMemberMapper.selectRole(boardId, userId);
        if (Constants.BoardRole.OWNER.equals(role)) {
            throw ErrorCode.PARAM_INVALID.toException("吧主不能取消关注自己管理的吧");
        }
        int affected = boardMemberMapper.delete(boardId, userId);
        if (affected > 0) {
            boardMapper.incrMemberCount(boardId, -1);
        }
    }

    // ---------------- UC46 修改吧资料 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void updateBoard(Long boardId, BoardSaveReq req) {
        requireBoard(boardId);
        boardOwnerChecker.check(boardId);

        Board board = new Board();
        board.setId(boardId);
        board.setDescription(req.getDescription());
        board.setAvatar(req.getAvatar());
        boardMapper.updateProfile(board);
    }

    // ---------------- UC47 发布吧公告 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void updateNotice(Long boardId, String notice) {
        requireBoard(boardId);
        boardOwnerChecker.check(boardId);
        boardMapper.updateNotice(boardId, notice);
    }

    // ---------------- UC49 查看吧内统计 ----------------

    public BoardStatisticsVO statistics(Long boardId) {
        requireBoard(boardId);
        boardOwnerChecker.check(boardId);

        Board board = boardMapper.selectById(boardId);
        BoardStatisticsVO vo = new BoardStatisticsVO();
        vo.setPostCount(board.getPostCount());
        vo.setMemberCount(board.getMemberCount());

        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        vo.setTodayPostCount(boardMapper.countTodayPosts(boardId, todayStart));

        // 近 7 日趋势：把 SQL 返回的稀疏结果补成 7 个连续日期，避免前端画图断点
        LocalDateTime since = LocalDate.now().minusDays(6).atStartOfDay();
        Map<String, Integer> counted = new LinkedHashMap<>();
        for (Map<String, Object> row : boardMapper.selectBoardTrend(boardId, since)) {
            counted.put(String.valueOf(row.get("date")), toInt(row.get("count")));
        }
        List<BoardStatisticsVO.TrendItem> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            String date = LocalDate.now().minusDays(i).toString();
            BoardStatisticsVO.TrendItem item = new BoardStatisticsVO.TrendItem();
            item.setDate(date);
            item.setCount(counted.getOrDefault(date, 0));
            trend.add(item);
        }
        vo.setTrend(trend);
        return vo;
    }

    // ---------------- 内部工具 ----------------

    private void requireBoard(Long boardId) {
        if (boardId == null || boardMapper.selectById(boardId) == null) {
            throw ErrorCode.NOT_FOUND.toException("该吧不存在");
        }
    }

    private int toInt(Object o) {
        if (o == null) {
            return 0;
        }
        if (o instanceof Number n) {
            return n.intValue();
        }
        return Integer.parseInt(o.toString());
    }
}
