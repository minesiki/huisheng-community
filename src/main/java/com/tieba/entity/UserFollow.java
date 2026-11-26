package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户关注关系 tb_user_follow（UC84 / UC85 / UC86）。
 *
 * <p><b>与「关注吧」的区别：</b>关注吧写在 {@code tb_board_member}，
 * 本表只表达「人关注人」，两套关系完全独立、互不影响。
 *
 * <p>取消关注直接删行，因此本表没有 {@code is_deleted}；
 * {@code uk_user_target} 唯一键让重复关注天然幂等。
 */
@Data
public class UserFollow {

    private Long id;
    /** 关注发起人（取自 Token，不接受客户端传入） */
    private Long userId;
    /** 被关注的人 */
    private Long targetUserId;
    private LocalDateTime createTime;
}
