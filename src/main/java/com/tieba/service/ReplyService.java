package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.dto.request.CreateReplyReq;
import com.tieba.dto.vo.ReplyVO;
import com.tieba.entity.Post;
import com.tieba.entity.Reply;
import com.tieba.entity.User;
import com.tieba.mapper.PostMapper;
import com.tieba.mapper.ReplyMapper;
import com.tieba.mapper.UserMapper;
import com.tieba.util.RateLimitUtil;
import com.tieba.util.SensitiveWordUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 回复（UC26、UC27、UC28、UC29）。
 *
 * <p><b>本类有全项目最典型的并发点：楼层号。</b>
 * 必须先 {@code UPDATE tb_post SET reply_count = reply_count + 1} 拿到行锁，再读新值作为楼层号；
 * 若先读再 +1，两个用户同时回复会算出相同楼层号（见 docs/01 第 6.2 节）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReplyService {

    /** @提及 的昵称匹配：中文、字母、数字、下划线，1–20 字 */
    private static final Pattern MENTION_PATTERN =
            Pattern.compile("@([\\u4e00-\\u9fa5A-Za-z0-9_]{1,20})");

    private final ReplyMapper replyMapper;
    private final PostMapper postMapper;
    private final UserMapper userMapper;
    private final SensitiveWordUtil sensitiveWordUtil;
    private final RateLimitUtil rateLimitUtil;
    private final NotificationService notificationService;

    // ---------------- UC26 / UC27 / UC28 发表回复 ----------------

    /**
     * 发表回复。三个用例共用一个方法，靠 {@code parentId} 区分：
     * <ul>
     *   <li>{@code parentId} 为空 → UC26 一级回复（占楼层）</li>
     *   <li>{@code parentId} 指向一级回复 → UC27 楼中楼</li>
     *   <li>内容含 {@code @昵称} → UC28 触发提及通知</li>
     * </ul>
     *
     * <p><b>parentId 归一化：</b>前端在多层楼中楼里点"回复"时拿到的可能是二级回复 ID，
     * 这属正常交互，服务端<b>自动上溯到其一级父级</b>再落库，而不是报错。
     * 由此保证数据不变式：{@code parent_id} 只会是 0 或一级回复 ID。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReplyVO create(Long postId, CreateReplyReq req) {
        Long userId = UserContext.getUserId();

        // 2. 校验帖子存在且未被删除
        Post post = postMapper.selectById(postId);
        if (post == null) {
            throw ErrorCode.NOT_FOUND.toException("帖子不存在");
        }
        // 4. 敏感词过滤
        if (sensitiveWordUtil.contains(req.getContent())) {
            throw ErrorCode.SENSITIVE_WORD.toException();
        }
        // 频率限制复用发帖阈值（T10）
        if (!rateLimitUtil.tryPost(userId)) {
            throw ErrorCode.POST_TOO_FREQUENT.toException();
        }

        // parentId 归一化
        Long parentId = null;
        Long replyToUserId = null;
        Long rawParentId = parseIdOrNull(req.getParentId());
        if (rawParentId != null) {
            Reply target = replyMapper.selectById(rawParentId);
            if (target == null) {
                throw ErrorCode.NOT_FOUND.toException("该回复已被删除");
            }
            // 被回复人 = 用户实际点的那条回复的作者（上溯前先取）
            replyToUserId = target.getUserId();
            parentId = (target.getParentId() == null || target.getParentId() == 0L)
                    ? target.getId()
                    : target.getParentId();
        }

        // 5–6. 一级回复才占楼层：先 UPDATE 拿行锁，再读新值
        Integer floorNo = null;
        if (parentId == null) {
            int affected = postMapper.incrReplyCount(postId);
            if (affected == 0) {
                // UPDATE 影响行数为 0 说明帖子已被并发删除，必须回滚
                throw ErrorCode.NOT_FOUND.toException("帖子不存在");
            }
            floorNo = postMapper.selectReplyCount(postId);
        }

        // 7. 写入回复
        Reply reply = new Reply();
        reply.setPostId(postId);
        reply.setUserId(userId);
        reply.setParentId(parentId == null ? 0L : parentId);
        reply.setReplyToUserId(replyToUserId);
        reply.setFloorNo(floorNo == null ? 0 : floorNo);
        reply.setContent(req.getContent());
        replyMapper.insert(reply);

        // 8. 被回复通知
        if (parentId != null && replyToUserId != null) {
            notificationService.saveAndPush(replyToUserId, userId, Constants.NotificationType.REPLY,
                    "有人回复了你", "有人回复了你的评论", Constants.TargetType.POST, postId);
        } else {
            notificationService.saveAndPush(post.getUserId(), userId, Constants.NotificationType.REPLY,
                    "有人回复了你的帖子",
                    "有人回复了你的帖子《" + post.getTitle() + "》",
                    Constants.TargetType.POST, postId);
        }

        // 9. @提及 通知（用户不存在则忽略，不报错）
        notifyMentions(req.getContent(), userId, postId, replyToUserId);

        return buildVO(reply, parentId, floorNo, replyToUserId);
    }

    /** 解析 @昵称 并逐个写通知；匹配不到用户就忽略 */
    private void notifyMentions(String content, Long senderId, Long postId, Long replyToUserId) {
        Set<String> nicknames = new LinkedHashSet<>();
        Matcher matcher = MENTION_PATTERN.matcher(content);
        while (matcher.find()) {
            nicknames.add(matcher.group(1));
        }
        if (nicknames.isEmpty()) {
            return;
        }
        for (String nickname : nicknames) {
            User mentioned = userMapper.selectByNickname(nickname);
            if (mentioned == null || mentioned.getId().equals(senderId)) {
                continue;
            }
            notificationService.saveAndPush(mentioned.getId(), senderId, Constants.NotificationType.MENTION,
                    "有人@了你", "有人在回复中@了你", Constants.TargetType.POST, postId);
        }
    }

    // ---------------- UC06 回复列表与楼中楼 ----------------

    /**
     * 一级回复列表。
     *
     * @param sort {@code hot} = 按点赞数倒序（帖子页默认用它 + {@code size=3} 展示"最热的三条"）；
     *             其它值（含 {@code null}）一律按楼层正序。
     *             <b>不认识的取值不报错、回落到默认</b>，避免调用方拼错参数就整个列表打不开。
     */
    public PageResult<ReplyVO> page(Long postId, Integer page, Integer size, String sort) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        String order = "hot".equalsIgnoreCase(sort) ? "hot" : "floor";
        Long currentUserId = UserContext.getUserIdOrNull();
        long total = replyMapper.countPage(postId);
        List<ReplyVO> records = total == 0
                ? List.of() : replyMapper.selectPage(postId, currentUserId, order, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    public List<ReplyVO> children(Long parentId) {
        return replyMapper.selectChildren(parentId, UserContext.getUserIdOrNull());
    }

    // ---------------- UC29 删除自己的回复 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void deleteOwn(Long replyId) {
        Long userId = UserContext.getUserId();
        Reply reply = replyMapper.selectById(replyId);
        if (reply == null) {
            throw ErrorCode.NOT_FOUND.toException("回复不存在");
        }
        if (!reply.getUserId().equals(userId)) {
            throw ErrorCode.NO_PERMISSION.toException("只能删除自己的回复");
        }
        replyMapper.logicalDelete(replyId);
    }

    // ---------------- 内部工具 ----------------

    private ReplyVO buildVO(Reply reply, Long parentId, Integer floorNo, Long replyToUserId) {
        ReplyVO vo = new ReplyVO();
        vo.setId(String.valueOf(reply.getId()));
        vo.setPostId(String.valueOf(reply.getPostId()));
        vo.setParentId(parentId == null ? null : String.valueOf(parentId));
        vo.setFloorNo(floorNo);   // 楼中楼为 null
        vo.setUserId(String.valueOf(reply.getUserId()));
        vo.setContent(reply.getContent());
        vo.setLikeCount(0);
        vo.setLiked(Constants.Bool.FALSE);
        vo.setIsOwner(Constants.Bool.TRUE);   // 刚发表的一定是自己的
        vo.setCreateTime(java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));

        User author = userMapper.selectById(reply.getUserId());
        if (author != null) {
            vo.setUserName(author.getNickname());
            vo.setUserAvatar(author.getAvatar());
        }
        if (replyToUserId != null) {
            vo.setReplyToUserId(String.valueOf(replyToUserId));
            User target = userMapper.selectById(replyToUserId);
            if (target != null) {
                vo.setReplyToUserName(target.getNickname());
            }
        }
        return vo;
    }

    private Long parseIdOrNull(String raw) {
        if (raw == null || raw.isBlank() || "null".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        try {
            long v = Long.parseLong(raw.trim());
            return v <= 0 ? null : v;
        } catch (NumberFormatException e) {
            throw ErrorCode.PARAM_INVALID.toException("parentId 不合法");
        }
    }

    /** 供后台批量删除回复使用 */
    @Transactional(rollbackFor = Exception.class)
    public void adminDelete(Long replyId) {
        Reply reply = replyMapper.selectById(replyId);
        if (reply == null) {
            throw ErrorCode.NOT_FOUND.toException("回复已删除或不存在");
        }
        replyMapper.logicalDelete(replyId);
        if (Objects.equals(reply.getParentId(), 0L)) {
            postMapper.decrReplyCount(reply.getPostId());
        }
    }
}
