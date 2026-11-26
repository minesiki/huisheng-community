package com.tieba.mapper;

import com.tieba.dto.vo.PostListVO;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 帖子收藏表 Mapper（docs/01 第 4.10 节）。
 *
 * <p>取消收藏 = 物理删除（同点赞的理由：uk_post_user 唯一键不允许逻辑删除）。
 */
@Mapper
public interface CollectMapper {

    @Select("SELECT COUNT(*) FROM tb_collect WHERE post_id = #{postId} AND user_id = #{userId}")
    int countByPostAndUser(@Param("postId") Long postId, @Param("userId") Long userId);

    /** 幂等收藏：已收藏则忽略 */
    @Insert("INSERT IGNORE INTO tb_collect (post_id, user_id) VALUES (#{postId}, #{userId})")
    int insertIgnore(@Param("postId") Long postId, @Param("userId") Long userId);

    @Delete("DELETE FROM tb_collect WHERE post_id = #{postId} AND user_id = #{userId}")
    int delete(@Param("postId") Long postId, @Param("userId") Long userId);

    /** 我的收藏（UC15）：已删除的帖子过滤掉 */
    @Select("SELECT p.id, p.board_id, LEFT(p.content, 100) AS summary, p.title, "
            + "       p.view_count, p.reply_count, p.like_count, p.is_top, p.is_essence, "
            + "       p.last_reply_time, p.create_time, "
            + "       b.name AS boardName, u.nickname AS authorName, u.avatar AS authorAvatar "
            + "FROM tb_collect c "
            + "JOIN tb_post p ON p.id = c.post_id AND p.is_deleted = 0 "
            + "JOIN tb_board b ON b.id = p.board_id AND b.is_deleted = 0 "
            + "JOIN tb_user u ON u.id = p.user_id "
            + "WHERE c.user_id = #{userId} "
            + "ORDER BY c.create_time DESC LIMIT #{offset}, #{size}")
    List<PostListVO> selectMyCollects(@Param("userId") Long userId,
                                      @Param("offset") int offset,
                                      @Param("size") int size);

    @Select("SELECT COUNT(*) FROM tb_collect c JOIN tb_post p ON p.id = c.post_id AND p.is_deleted = 0 "
            + "WHERE c.user_id = #{userId}")
    long countMyCollects(@Param("userId") Long userId);
}
