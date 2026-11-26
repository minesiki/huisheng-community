package com.tieba.mapper;

import com.tieba.entity.ReplyLike;
import org.apache.ibatis.annotations.*;

/** 回复赞踩表 Mapper（docs/01 第 4.9 节），结构与 {@link PostLikeMapper} 相同。 */
@Mapper
public interface ReplyLikeMapper {

    @Select("SELECT * FROM tb_reply_like WHERE reply_id = #{replyId} AND user_id = #{userId}")
    ReplyLike selectByReplyAndUser(@Param("replyId") Long replyId, @Param("userId") Long userId);

    @Insert("INSERT INTO tb_reply_like (reply_id, user_id, type) VALUES (#{replyId}, #{userId}, #{type})")
    int insert(@Param("replyId") Long replyId, @Param("userId") Long userId, @Param("type") int type);

    @Update("UPDATE tb_reply_like SET type = #{type} WHERE reply_id = #{replyId} AND user_id = #{userId}")
    int updateType(@Param("replyId") Long replyId, @Param("userId") Long userId, @Param("type") int type);

    @Delete("DELETE FROM tb_reply_like WHERE reply_id = #{replyId} AND user_id = #{userId}")
    int delete(@Param("replyId") Long replyId, @Param("userId") Long userId);

    @Insert("INSERT IGNORE INTO tb_reply_like (reply_id, user_id, type) "
            + "VALUES (#{replyId}, #{userId}, #{type})")
    int insertIgnore(@Param("replyId") Long replyId, @Param("userId") Long userId, @Param("type") int type);
}
