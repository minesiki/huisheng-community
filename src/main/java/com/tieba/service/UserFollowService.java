package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.dto.vo.FollowingUserVO;
import com.tieba.dto.vo.UserProfileVO;
import com.tieba.entity.User;
import com.tieba.mapper.UserFollowMapper;
import com.tieba.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * 人物关注（UC84 关注用户 / UC85 取消关注用户 / UC86 查看我关注的用户）。
 *
 * <p>这是 docs/EXTENSIONS.md 约定的追加需求，与"关注吧"（{@code BoardService}）彼此独立。
 *
 * <p><b>三条硬规则（契约里明确要求）：</b>
 * <ol>
 *   <li><b>身份只从 Token 取</b>——绝不接受客户端传来的"当前用户 ID"，否则可以伪造关注关系</li>
 *   <li><b>幂等</b>——重复关注不增加计数，重复取消不报错（靠唯一键 + INSERT IGNORE / DELETE）</li>
 *   <li><b>不能关注自己 / 不存在 / 已注销 / 已封禁的用户</b></li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserFollowService {

    private final UserFollowMapper userFollowMapper;
    private final UserMapper userMapper;

    // ---------------- UC84 关注用户 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void follow(Long targetUserId) {
        Long me = UserContext.getUserId();
        if (Objects.equals(me, targetUserId)) {
            throw ErrorCode.PARAM_INVALID.toException("不能关注自己");
        }
        User target = userMapper.selectById(targetUserId);
        if (target == null) {
            throw ErrorCode.NOT_FOUND.toException("用户不存在");
        }
        if (Objects.equals(target.getStatus(), Constants.UserStatus.BANNED)) {
            throw ErrorCode.PARAM_INVALID.toException("该用户已被封禁，无法关注");
        }
        // 幂等：已关注过时影响行数为 0，不报错、不重复计数
        userFollowMapper.insertIgnore(me, targetUserId);
    }

    // ---------------- UC85 取消关注用户 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void unfollow(Long targetUserId) {
        Long me = UserContext.getUserId();
        if (Objects.equals(me, targetUserId)) {
            throw ErrorCode.PARAM_INVALID.toException("不能取消关注自己");
        }
        // 幂等：本来就没关注时影响行数为 0，不报错
        userFollowMapper.delete(me, targetUserId);
    }

    // ---------------- UC86 查看我关注的用户 ----------------

    public PageResult<FollowingUserVO> pageFollowing(String keyword, Integer page, Integer size) {
        Long me = UserContext.getUserId();
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);

        int total = userFollowMapper.countFollowingWithKeyword(me, kw);
        if (total == 0) {
            return PageResult.empty(p, s);
        }
        List<FollowingUserVO> records =
                userFollowMapper.selectFollowing(me, kw, PageResult.offset(p, s), s);
        // 列表里每条要显示 TA 的粉丝数/关注数，这里逐条查。
        // 一页最多 50 条、每条 2 个走索引的 COUNT，本地开销可忽略；
        // 若要再省可以改成一次 IN 查询批量取，当前规模下没必要，优先保持可读。
        for (FollowingUserVO vo : records) {
            Long targetId = Long.valueOf(vo.getId());
            vo.setFollowed(1);   // 能出现在"我关注的人"里，必然已关注
            vo.setFollowerCount(userFollowMapper.countFollowers(targetId));
            vo.setFollowingCount(userFollowMapper.countFollowing(targetId));
        }
        return PageResult.of(total, p, s, records);
    }

    // ---------------- 供 UserService 复用的关系填充 ----------------

    /**
     * 给一个用户资料补上「我是否关注他」与关注/粉丝数。
     *
     * <p>{@code viewerId} 为 {@code null}（游客）时 {@code followed} 恒为 0，
     * 与 {@code PostDetailVO.liked} 在游客场景下的处理方式保持一致。
     */
    public void fillRelation(UserProfileVO vo, Long viewerId) {
        if (vo == null || vo.getId() == null) {
            return;
        }
        Long targetId = Long.valueOf(vo.getId());
        vo.setFollowed(viewerId == null ? 0 : (userFollowMapper.exists(viewerId, targetId) > 0 ? 1 : 0));
        vo.setFollowerCount(userFollowMapper.countFollowers(targetId));
        vo.setFollowingCount(userFollowMapper.countFollowing(targetId));
    }
}
