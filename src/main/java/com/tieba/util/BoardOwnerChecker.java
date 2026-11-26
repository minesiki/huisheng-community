package com.tieba.util;

import com.tieba.common.ErrorCode;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.entity.Post;
import com.tieba.mapper.BoardMemberMapper;
import com.tieba.mapper.PostMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 吧主权限判定（技术项：权限校验）。
 *
 * <p><b>为什么不用"注解 + 拦截器"而放在 Service 里显式调用：</b>
 * 吧主校验必须带上 {@code boardId}，而对于 {@code /posts/{postId}/essence} 这类接口，
 * boardId 要由 postId 反查得到。若用注解，拦截器必须解析方法参数名与路径变量，
 * 写法脆弱且出错时很难定位。显式调用一眼能看清"校验的是哪个吧"，也便于在 Service 里
 * 与事务、其他校验组合。
 *
 * <p><b>安全要点：</b>必须校验"是<b>该内容所属吧</b>的吧主"，而不是"是不是某个吧的吧主"。
 * 后者会造成跨吧越权（A 吧吧主能删 B 吧的帖子，见 docs/02 UC45 注意事项）。
 */
@Component
@RequiredArgsConstructor
public class BoardOwnerChecker {

    private final BoardMemberMapper boardMemberMapper;
    private final PostMapper postMapper;

    /** 校验当前登录用户是否是该吧的 owner；否则抛 403 / 10103 */
    public void check(Long boardId) {
        if (boardId == null) {
            throw ErrorCode.NOT_FOUND.toException("吧不存在");
        }
        Long userId = UserContext.getUserId();
        String role = boardMemberMapper.selectRole(boardId, userId);
        if (!Constants.BoardRole.OWNER.equals(role)) {
            throw ErrorCode.NOT_BOARD_OWNER.toException();
        }
    }

    /** 判断（不抛异常），用于前端展示类逻辑 */
    public boolean isOwner(Long boardId) {
        Long userId = UserContext.getUserIdOrNull();
        if (userId == null || boardId == null) {
            return false;
        }
        return Constants.BoardRole.OWNER.equals(boardMemberMapper.selectRole(boardId, userId));
    }

    /**
     * 由帖子反查所属吧再校验——用于 {@code /posts/{postId}/essence}、{@code /posts/{postId}/top}
     * 这类以帖子为主体的接口。
     *
     * @return 该帖所属的吧 ID（调用方常常还需要它）
     */
    public Long checkByPost(Long postId) {
        Post post = postMapper.selectById(postId);
        if (post == null) {
            throw ErrorCode.NOT_FOUND.toException("帖子不存在");
        }
        check(post.getBoardId());
        return post.getBoardId();
    }
}
