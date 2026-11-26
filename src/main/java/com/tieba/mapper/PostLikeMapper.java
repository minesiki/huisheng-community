package com.tieba.mapper;

import com.tieba.entity.PostLike;
import org.apache.ibatis.annotations.*;

/**
 * 帖子赞踩表 Mapper（docs/01 第 4.8 / 6.5.3 节）。
 *
 * <p>点赞与踩互斥，共用一行（靠 {@code type} 区分）。
 * <b>取消 = 物理删除</b>：本表有 uk_post_user 唯一键，逻辑删除会导致"取消后再点赞"撞唯一键。
 *
 * <p>并发保护：靠唯一键兜底，<b>不做"先查后插"</b>（高并发下会漏判）。
 */
@Mapper
public interface PostLikeMapper {

    @Select("SELECT * FROM tb_post_like WHERE post_id = #{postId} AND user_id = #{userId}")
    PostLike selectByPostAndUser(@Param("postId") Long postId, @Param("userId") Long userId);

    @Insert("INSERT INTO tb_post_like (post_id, user_id, type) VALUES (#{postId}, #{userId}, #{type})")
    int insert(@Param("postId") Long postId, @Param("userId") Long userId, @Param("type") int type);

    @Update("UPDATE tb_post_like SET type = #{type} WHERE post_id = #{postId} AND user_id = #{userId}")
    int updateType(@Param("postId") Long postId, @Param("userId") Long userId, @Param("type") int type);

    @Delete("DELETE FROM tb_post_like WHERE post_id = #{postId} AND user_id = #{userId}")
    int delete(@Param("postId") Long postId, @Param("userId") Long userId);

    /** 幂等插入：已存在则忽略（用于并发下的兜底） */
    @Insert("INSERT IGNORE INTO tb_post_like (post_id, user_id, type) "
            + "VALUES (#{postId}, #{userId}, #{type})")
    int insertIgnore(@Param("postId") Long postId, @Param("userId") Long userId, @Param("type") int type);
}
