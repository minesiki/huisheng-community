package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.dto.vo.PostListVO;
import com.tieba.dto.vo.ReplyVO;
import com.tieba.entity.Post;
import com.tieba.entity.Reply;
import com.tieba.mapper.BoardMapper;
import com.tieba.mapper.PostMapper;
import com.tieba.mapper.ReplyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 后台内容管理（UC67–UC73）。
 *
 * <p><b>UC71 批量删除：全成全败。</b>任一 ID 无效则整体拒绝并指明是哪个 ID，不做部分成功
 * （见 docs/02 UC71 规约，那里明确修掉了"整体事务"与"跳过并成功数"的矛盾表述）。
 *
 * <p>后台列表<b>包含已逻辑删除的记录</b>并用 {@code isDeleted} 标记，这样 UC70 恢复功能才有入口。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminContentService {

    private final PostMapper postMapper;
    private final ReplyMapper replyMapper;
    private final BoardMapper boardMapper;
    private final NotificationService notificationService;
    private final ReplyService replyService;

    // ---------------- UC67 / UC68 帖子列表与多条件筛选 ----------------

    public PageResult<PostListVO> postPage(Long boardId, Long userId, String keyword,
                                           Integer isDeleted, Integer page, Integer size) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        long total = postMapper.countAdminPage(boardId, userId, kw, isDeleted);
        List<PostListVO> records = total == 0
                ? List.of() : postMapper.selectAdminPage(boardId, userId, kw, isDeleted,
                PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    // ---------------- UC69 删除帖子 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void deletePost(Long postId) {
        Post post = postMapper.selectById(postId);
        if (post == null) {
            throw ErrorCode.NOT_FOUND.toException("帖子已删除或不存在");
        }
        postMapper.logicalDelete(postId);
        boardMapper.incrPostCount(post.getBoardId(), -1);

        notificationService.saveAndPush(post.getUserId(), null, Constants.NotificationType.SYSTEM,
                "你的帖子已被删除", "你的帖子《" + post.getTitle() + "》因违规被管理员删除",
                Constants.TargetType.POST, postId);
        log.info("管理员 {} 删除了帖子 {}", UserContext.getUserId(), postId);
    }

    // ---------------- UC70 恢复帖子 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void restorePost(Long postId) {
        Post post = postMapper.selectByIdIncludeDeleted(postId);
        if (post == null) {
            throw ErrorCode.NOT_FOUND.toException("帖子不存在");
        }
        if (!Integer.valueOf(Constants.Bool.TRUE).equals(post.getIsDeleted())) {
            throw ErrorCode.PARAM_INVALID.toException("该帖子未被删除");
        }
        postMapper.restore(postId);
        boardMapper.incrPostCount(post.getBoardId(), 1);
        // 图片记录在逻辑删除时并未清理，所以恢复后图片仍在（docs/01 第 4.6 节）
        log.info("管理员 {} 恢复了帖子 {}", UserContext.getUserId(), postId);
    }

    // ---------------- UC71 批量删除帖子（全成全败） ----------------

    /**
     * 批量删除。
     *
     * <p>先<b>逐条校验</b>（存在且未被删除），任一不满足立即抛异常整体回滚；
     * 全部校验通过后才在同一事务内统一置删。这样不会留下"删了一半"的中间状态。
     */
    @Transactional(rollbackFor = Exception.class)
    public int batchDeletePosts(List<String> rawIds) {
        if (rawIds == null || rawIds.isEmpty()) {
            throw ErrorCode.PARAM_INVALID.toException("请至少选择一条记录");
        }
        if (rawIds.size() > 100) {
            throw ErrorCode.PARAM_INVALID.toException("单次批量操作最多 100 条");
        }

        List<Long> ids = rawIds.stream().map(this::parseId).toList();

        // 第一阶段：全部校验
        for (Long id : ids) {
            Post post = postMapper.selectById(id);
            if (post == null) {
                throw ErrorCode.PARAM_INVALID.toException("ID " + id + " 对应的帖子不存在或已被删除，已全部取消");
            }
        }
        // 第二阶段：统一执行
        for (Long id : ids) {
            Post post = postMapper.selectById(id);
            postMapper.logicalDelete(id);
            boardMapper.incrPostCount(post.getBoardId(), -1);
        }
        log.info("管理员 {} 批量删除了 {} 条帖子", UserContext.getUserId(), ids.size());
        return ids.size();
    }

    // ---------------- UC72 / UC73 回复列表与删除 ----------------

    public PageResult<ReplyVO> replyPage(Long postId, Integer isDeleted, Integer page, Integer size) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = replyMapper.countAdminPage(postId, isDeleted);
        List<ReplyVO> records = total == 0
                ? List.of() : replyMapper.selectAdminPage(postId, isDeleted, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteReply(Long replyId) {
        Reply reply = replyMapper.selectById(replyId);
        if (reply == null) {
            throw ErrorCode.NOT_FOUND.toException("回复已删除或不存在");
        }
        replyService.adminDelete(replyId);
        log.info("管理员 {} 删除了回复 {}", UserContext.getUserId(), replyId);
    }

    private Long parseId(String raw) {
        try {
            return Long.valueOf(raw.trim());
        } catch (Exception e) {
            throw ErrorCode.PARAM_INVALID.toException("ID 不合法：" + raw);
        }
    }

    // ---------------- T12 导出帖子（CSV 实现） ----------------

    /**
     * 导出帖子为 CSV。
     *
     * <p><b>实现说明（有意偏离文档）：</b>docs/02 的 T12 写的是"EasyExcel 导出"。
     * 但本机 Maven 本地仓库没有 POI / EasyExcel，引新依赖有风险；因此改用
     * <b>零依赖的 CSV</b>：带 UTF-8 BOM（Excel 双击即可正确显示中文），
     * 单次最多导出 5000 行。若必须 xlsx，再另引 EasyExcel 即可，导出入口不需要改。
     */
    public byte[] exportPostsCsv(Long boardId, Long userId, String keyword, Integer isDeleted) {
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        List<PostListVO> rows = postMapper.selectAdminPage(boardId, userId, kw, isDeleted, 0, 5000);

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');   // UTF-8 BOM，避免 Excel 打开中文乱码
        sb.append("ID,所属吧,标题,作者,浏览量,回复数,点赞数,置顶,加精,已删除,发布时间\n");
        for (PostListVO p : rows) {
            sb.append(csv(p.getId())).append(',')
              .append(csv(p.getBoardName())).append(',')
              .append(csv(p.getTitle())).append(',')
              .append(csv(p.getAuthorName())).append(',')
              .append(nullToZero(p.getViewCount())).append(',')
              .append(nullToZero(p.getReplyCount())).append(',')
              .append(nullToZero(p.getLikeCount())).append(',')
              .append(csv(boolText(p.getIsTop()))).append(',')
              .append(csv(boolText(p.getIsEssence()))).append(',')
              .append(csv(boolText(p.getIsDeleted()))).append(',')
              .append(csv(p.getCreateTime())).append('\n');
        }
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private int nullToZero(Integer v) {
        return v == null ? 0 : v;
    }

    private String boolText(Integer v) {
        if (v == null) {
            return "";
        }
        return v == 1 ? "是" : "否";
    }

    /** CSV 字段转义：含逗号/引号/换行时用双引号包裹，内部引号翻倍 */
    private String csv(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.replace("\r", " ").replace("\n", " ");
        if (s.contains(",") || s.contains("\"")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
