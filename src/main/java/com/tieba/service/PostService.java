package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.dto.request.CreatePostReq;
import com.tieba.dto.vo.PostDetailVO;
import com.tieba.dto.vo.PostListVO;
import com.tieba.entity.Board;
import com.tieba.entity.Post;
import com.tieba.entity.PostLike;
import com.tieba.mapper.BoardMapper;
import com.tieba.mapper.CollectMapper;
import com.tieba.mapper.PostImageMapper;
import com.tieba.mapper.PostLikeMapper;
import com.tieba.mapper.PostMapper;
import com.tieba.util.BoardOwnerChecker;
import com.tieba.util.IpUtil;
import com.tieba.util.RateLimitUtil;
import com.tieba.util.SensitiveWordUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * 帖子：浏览、搜索、发帖、编辑、删除、加精、置顶
 * （UC03、UC04、UC05、UC06、UC22、UC23、UC24、UC41–UC44）。
 *
 * <p>实现对照 docs/02 第 5 节的用例规约，主流程步骤与代码顺序一一对应。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PostService {

    private final PostMapper postMapper;
    private final PostImageMapper postImageMapper;
    private final PostLikeMapper postLikeMapper;
    private final CollectMapper collectMapper;
    private final BoardMapper boardMapper;
    private final SensitiveWordUtil sensitiveWordUtil;
    private final RateLimitUtil rateLimitUtil;
    private final BoardOwnerChecker boardOwnerChecker;
    private final NotificationService notificationService;
    private final HotSearchService hotSearchService;

    /** 每个吧置顶帖上限，取值来自 docs/02 UC43 与 application.yml */
    @org.springframework.beans.factory.annotation.Value("${tieba.post.top-limit-per-board:3}")
    private int topLimitPerBoard;

    // ---------------- UC03 / UC04 帖子列表 ----------------

    public PageResult<PostListVO> page(Long boardId, String sort, Integer page, Integer size) {
        requireBoard(boardId);
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        String effectiveSort = (sort == null || sort.isBlank()) ? "latest" : sort;
        long total = postMapper.countPage(boardId, effectiveSort);
        List<PostListVO> records = total == 0
                ? List.of() : postMapper.selectPage(boardId, effectiveSort, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    // ---------------- UC05 搜索帖子 ----------------

    public PageResult<PostListVO> search(String keyword, Integer page, Integer size) {
        if (keyword == null || keyword.isBlank()) {
            throw ErrorCode.PARAM_INVALID.toException("请输入搜索关键字");
        }
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        String kw = keyword.trim();
        long total = postMapper.countSearch(kw);
        List<PostListVO> records = total == 0
                ? List.of() : postMapper.search(kw, PageResult.offset(p, s), s);
        // 热搜榜记账（UC83）：只在第 1 页记一次，翻页不重复计数。
        // 放在这里而不是 Controller，是为了保证"只有真正走完搜索流程的请求"才计数。
        if (p == 1) {
            hotSearchService.record(kw, UserContext.getUserIdOrNull(), IpUtil.currentIp());
        }
        return PageResult.of(total, p, s, records);
    }

    // ---------------- UC06 帖子详情 ----------------

    /**
     * 帖子详情。
     *
     * <p>浏览量走 Redis 累加（不写库），互动状态按游客场景规则填充：
     * <b>未登录时 liked / disliked / collected 一律为 0</b>，不返回 null。
     */
    public PostDetailVO detail(Long postId) {
        PostDetailVO vo = postMapper.selectDetail(postId);
        if (vo == null) {
            throw ErrorCode.NOT_FOUND.toException("帖子不存在");
        }

        // 浏览量只打 Redis，由定时任务批量回写（docs/01 第 6.4 节）
        rateLimitUtil.incrViewCount(postId);

        vo.setImageUrls(postImageMapper.selectUrlsByPostId(postId));

        int liked = Constants.Bool.FALSE;
        int disliked = Constants.Bool.FALSE;
        int collected = Constants.Bool.FALSE;

        Long userId = UserContext.getUserIdOrNull();
        if (userId != null) {
            PostLike like = postLikeMapper.selectByPostAndUser(postId, userId);
            if (like != null) {
                if (Objects.equals(like.getType(), Constants.LikeType.LIKE)) {
                    liked = Constants.Bool.TRUE;
                } else if (Objects.equals(like.getType(), Constants.LikeType.DISLIKE)) {
                    disliked = Constants.Bool.TRUE;
                }
            }
            collected = collectMapper.countByPostAndUser(postId, userId) > 0
                    ? Constants.Bool.TRUE : Constants.Bool.FALSE;
        }
        vo.setLiked(liked);
        vo.setDisliked(disliked);
        vo.setCollected(collected);
        return vo;
    }

    // ---------------- UC22 发帖 ----------------

    /**
     * 发帖。主流程 9 步见 docs/02 UC22 规约。
     *
     * <p>步骤 2–5 是校验，6–8 是写库，<b>6–8 必须在同一事务内</b>，
     * 任一失败整体回滚（备选流 8a）。
     */
    @Transactional(rollbackFor = Exception.class)
    public String create(CreatePostReq req) {
        Long userId = UserContext.getUserId();
        Long boardId = parseId(req.getBoardId(), "吧 ID 不合法");

        // 2. 校验吧存在且启用
        Board board = boardMapper.selectById(boardId);
        if (board == null || !Objects.equals(board.getStatus(), 1)) {
            throw ErrorCode.NOT_FOUND.toException("该吧不存在或已关闭");
        }

        // 3. 标题与正文长度由 @Valid 提前拦截（上限见 docs/00 第 6 节），此处不再重复

        // 4. 敏感词过滤（T08）
        if (sensitiveWordUtil.contains(req.getTitle()) || sensitiveWordUtil.contains(req.getContent())) {
            throw ErrorCode.SENSITIVE_WORD.toException();
        }

        // 5. 发帖频率限制（T10）
        if (!rateLimitUtil.tryPost(userId)) {
            throw ErrorCode.POST_TOO_FREQUENT.toException();
        }

        // 6. 写入帖子
        Post post = new Post();
        post.setBoardId(boardId);
        post.setUserId(userId);
        post.setTitle(req.getTitle());
        post.setContent(req.getContent());
        postMapper.insert(post);

        // 7. 写入图片
        if (req.getImageUrls() != null && !req.getImageUrls().isEmpty()) {
            postImageMapper.batchInsert(post.getId(), req.getImageUrls());
        }

        // 8. 吧帖子数 +1（失败则整体回滚）
        boardMapper.incrPostCount(boardId, 1);

        log.info("用户 {} 在吧 {} 发帖成功，postId={}", userId, boardId, post.getId());
        return String.valueOf(post.getId());
    }

    // ---------------- UC23 编辑自己的帖子 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void update(Long postId, CreatePostReq req) {
        Long userId = UserContext.getUserId();
        Post post = postMapper.selectById(postId);
        if (post == null) {
            throw ErrorCode.NOT_FOUND.toException("帖子不存在");
        }
        // 备选流：非作者 403
        if (!post.getUserId().equals(userId)) {
            throw ErrorCode.NO_PERMISSION.toException("只能编辑自己的帖子");
        }
        // 备选流：已加精/置顶的帖子不可编辑
        if (Objects.equals(post.getIsEssence(), Constants.Bool.TRUE)
                || Objects.equals(post.getIsTop(), Constants.Bool.TRUE)) {
            throw ErrorCode.PARAM_INVALID.toException("已加精或已置顶的帖子不可编辑");
        }
        // 重新做敏感词过滤
        if (sensitiveWordUtil.contains(req.getTitle()) || sensitiveWordUtil.contains(req.getContent())) {
            throw ErrorCode.SENSITIVE_WORD.toException();
        }

        Post update = new Post();
        update.setId(postId);
        update.setTitle(req.getTitle());
        update.setContent(req.getContent());
        postMapper.updateContent(update);

        // 重建图片列表
        if (req.getImageUrls() != null) {
            postImageMapper.deleteByPostId(postId);
            if (!req.getImageUrls().isEmpty()) {
                postImageMapper.batchInsert(postId, req.getImageUrls());
            }
        }
    }

    // ---------------- UC24 删除自己的帖子 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void deleteOwn(Long postId) {
        Long userId = UserContext.getUserId();
        Post post = postMapper.selectById(postId);
        if (post == null) {
            throw ErrorCode.NOT_FOUND.toException("帖子不存在");
        }
        if (!post.getUserId().equals(userId)) {
            throw ErrorCode.NO_PERMISSION.toException("只能删除自己的帖子");
        }
        postMapper.logicalDelete(postId);
        boardMapper.incrPostCount(post.getBoardId(), -1);
    }

    // ---------------- UC41 / UC42 加精与取消加精 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void setEssence(Long postId, boolean value) {
        // 由帖子反查所属吧再校验吧主身份——必须校验"这个帖子所在吧"的吧主
        Long boardId = boardOwnerChecker.checkByPost(postId);

        int flag = value ? Constants.Bool.TRUE : Constants.Bool.FALSE;
        postMapper.updateEssence(postId, flag);

        if (value) {
            Post post = postMapper.selectById(postId);
            notificationService.saveAndPush(post.getUserId(), UserContext.getUserId(),
                    Constants.NotificationType.ESSENCE, "你的帖子被加精了",
                    "你的帖子《" + post.getTitle() + "》被吧主设为精华",
                    Constants.TargetType.POST, post.getId());
        }
        log.info("帖子 {} 加精状态更新为 {}（操作吧 {}）", postId, flag, boardId);
    }

    // ---------------- UC43 / UC44 置顶与取消置顶 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void setTop(Long postId, boolean value) {
        Long boardId = boardOwnerChecker.checkByPost(postId);

        if (value) {
            // 硬上限见 docs/02 UC43：每吧最多 3 条置顶
            int currentTop = postMapper.countTopByBoard(boardId);
            Post post = postMapper.selectById(postId);
            if (!Objects.equals(post.getIsTop(), Constants.Bool.TRUE) && currentTop >= topLimitPerBoard) {
                throw ErrorCode.TOP_LIMIT_EXCEEDED.toException(
                        "置顶帖已达 " + topLimitPerBoard + " 条上限，请先取消其他置顶");
            }
        }

        int flag = value ? Constants.Bool.TRUE : Constants.Bool.FALSE;
        postMapper.updateTop(postId, flag);

        if (value) {
            Post post = postMapper.selectById(postId);
            notificationService.saveAndPush(post.getUserId(), UserContext.getUserId(),
                    Constants.NotificationType.TOP, "你的帖子被置顶了",
                    "你的帖子《" + post.getTitle() + "》被吧主置顶",
                    Constants.TargetType.POST, post.getId());
        }
    }

    // ---------------- UC45 吧主删除本吧帖子 ----------------

    /**
     * 吧主删除本吧的帖子。
     *
     * <p><b>关键安全校验：</b>必须校验"是<b>该帖所属吧</b>的吧主"，而不是"是不是某个吧的吧主"。
     * 只校验后者会造成跨吧越权（A 吧吧主能删 B 吧的帖子，见 docs/02 UC45 注意事项）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void ownerDelete(Long boardId, Long postId) {
        boardOwnerChecker.check(boardId);

        Post post = postMapper.selectById(postId);
        if (post == null) {
            throw ErrorCode.NOT_FOUND.toException("帖子不存在");
        }
        // 再兜一层：帖子必须属于路径里的这个吧
        if (!post.getBoardId().equals(boardId)) {
            throw ErrorCode.NO_PERMISSION.toException("该帖子不属于本吧");
        }

        postMapper.logicalDelete(postId);
        boardMapper.incrPostCount(boardId, -1);

        notificationService.saveAndPush(post.getUserId(), UserContext.getUserId(),
                Constants.NotificationType.SYSTEM, "你的帖子已被删除",
                "你的帖子《" + post.getTitle() + "》被吧主删除",
                Constants.TargetType.POST, postId);

        log.info("吧主 {} 删除了吧 {} 下的帖子 {}", UserContext.getUserId(), boardId, postId);
    }

    // ---------------- 内部工具 ----------------

    private void requireBoard(Long boardId) {
        if (boardId == null || boardMapper.selectById(boardId) == null) {
            throw ErrorCode.NOT_FOUND.toException("该吧不存在");
        }
    }

    private Long parseId(String raw, String message) {
        if (raw == null || raw.isBlank()) {
            throw ErrorCode.PARAM_INVALID.toException(message);
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException e) {
            throw ErrorCode.PARAM_INVALID.toException(message);
        }
    }
}
