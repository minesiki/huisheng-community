package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.entity.Post;
import com.tieba.entity.PostLike;
import com.tieba.entity.Reply;
import com.tieba.entity.ReplyLike;
import com.tieba.mapper.CollectMapper;
import com.tieba.mapper.PostLikeMapper;
import com.tieba.mapper.PostMapper;
import com.tieba.mapper.ReplyLikeMapper;
import com.tieba.mapper.ReplyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * 互动：点赞 / 踩 / 收藏（UC30–UC35）。
 *
 * <p><b>统一并发原则（docs/01 第 6.5.3 节）：</b>
 * 凡是"同一用户对同一目标只能有一条记录"的场景，一律<b>靠数据库唯一键兜底</b>，
 * 不靠应用层"先查后写"。
 *
 * <p><b>全部操作幂等：</b>重复点赞/重复取消都返回成功，不报错（docs/03 第 1.4 节幂等约定）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InteractionService {

    private final PostLikeMapper postLikeMapper;
    private final ReplyLikeMapper replyLikeMapper;
    private final CollectMapper collectMapper;
    private final PostMapper postMapper;
    private final ReplyMapper replyMapper;

    // ---------------- UC30 点赞帖子 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void likePost(Long postId) {
        Long userId = UserContext.getUserId();
        requirePost(postId);

        PostLike existing = postLikeMapper.selectByPostAndUser(postId, userId);
        if (existing == null) {
            try {
                postLikeMapper.insert(postId, userId, Constants.LikeType.LIKE);
                postMapper.incrLikeCount(postId, 1);
            } catch (DuplicateKeyException e) {
                // 并发下另一个请求已插入，按幂等处理
                log.debug("并发点赞冲突，按幂等处理 postId={} userId={}", postId, userId);
            }
        } else if (Objects.equals(existing.getType(), Constants.LikeType.DISLIKE)) {
            // 原来是踩 → 改成赞，两个计数都要调整
            postLikeMapper.updateType(postId, userId, Constants.LikeType.LIKE);
            postMapper.incrLikeCount(postId, 1);
            postMapper.incrDislikeCount(postId, -1);
        }
        // 已点赞 → 幂等，什么都不做
    }

    // ---------------- UC31 取消点赞帖子 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void unlikePost(Long postId) {
        Long userId = UserContext.getUserId();
        PostLike existing = postLikeMapper.selectByPostAndUser(postId, userId);
        if (existing != null && Objects.equals(existing.getType(), Constants.LikeType.LIKE)) {
            postLikeMapper.delete(postId, userId);
            postMapper.incrLikeCount(postId, -1);
        }
        // 未点赞/原为踩 → 幂等返回
    }

    // ---------------- UC32 踩帖子 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void dislikePost(Long postId) {
        Long userId = UserContext.getUserId();
        requirePost(postId);

        PostLike existing = postLikeMapper.selectByPostAndUser(postId, userId);
        if (existing == null) {
            try {
                postLikeMapper.insert(postId, userId, Constants.LikeType.DISLIKE);
                postMapper.incrDislikeCount(postId, 1);
            } catch (DuplicateKeyException e) {
                log.debug("并发点踩冲突，按幂等处理 postId={} userId={}", postId, userId);
            }
        } else if (Objects.equals(existing.getType(), Constants.LikeType.LIKE)) {
            postLikeMapper.updateType(postId, userId, Constants.LikeType.DISLIKE);
            postMapper.incrDislikeCount(postId, 1);
            postMapper.incrLikeCount(postId, -1);
        }
    }

    // ---------------- UC33 / UC34 收藏与取消收藏 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void collectPost(Long postId) {
        Long userId = UserContext.getUserId();
        requirePost(postId);

        int affected = collectMapper.insertIgnore(postId, userId);
        if (affected > 0) {
            postMapper.incrCollectCount(postId, 1);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void uncollectPost(Long postId) {
        Long userId = UserContext.getUserId();
        int affected = collectMapper.delete(postId, userId);
        if (affected > 0) {
            postMapper.incrCollectCount(postId, -1);
        }
    }

    // ---------------- UC35 点赞回复 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void likeReply(Long replyId) {
        Long userId = UserContext.getUserId();
        Reply reply = replyMapper.selectById(replyId);
        if (reply == null) {
            throw ErrorCode.NOT_FOUND.toException("回复不存在");
        }

        ReplyLike existing = replyLikeMapper.selectByReplyAndUser(replyId, userId);
        if (existing == null) {
            try {
                replyLikeMapper.insert(replyId, userId, Constants.LikeType.LIKE);
                replyMapper.incrLikeCount(replyId, 1);
            } catch (DuplicateKeyException e) {
                log.debug("并发点赞回复冲突，按幂等处理 replyId={} userId={}", replyId, userId);
            }
        } else if (Objects.equals(existing.getType(), Constants.LikeType.DISLIKE)) {
            replyLikeMapper.updateType(replyId, userId, Constants.LikeType.LIKE);
            replyMapper.incrLikeCount(replyId, 1);
        }
    }

    // ---------------- 内部工具 ----------------

    private void requirePost(Long postId) {
        Post post = postMapper.selectById(postId);
        if (post == null) {
            throw ErrorCode.NOT_FOUND.toException("帖子不存在");
        }
    }
}
