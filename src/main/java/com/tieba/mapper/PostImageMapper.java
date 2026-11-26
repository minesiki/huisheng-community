package com.tieba.mapper;

import com.tieba.entity.PostImage;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 帖子图片表 Mapper（docs/01 第 4.6 节）。
 *
 * <p>帖子逻辑删除时本表数据<b>保留</b>，所以"恢复帖子"（UC70）后图片仍在。
 * 因此这里没有逻辑删除，只有随帖子物理清理时才删。
 */
@Mapper
public interface PostImageMapper {

    /** 批量插入帖子图片 */
    @org.apache.ibatis.annotations.Insert("<script>"
            + "INSERT INTO tb_post_image (post_id, url, sort) VALUES "
            + "<foreach collection='urls' item='url' index='idx' separator=','>"
            + "(#{postId}, #{url}, #{idx})"
            + "</foreach>"
            + "</script>")
    int batchInsert(@Param("postId") Long postId, @Param("urls") List<String> urls);

    @Select("SELECT tb_post_image.id, post_id, url, sort, create_time FROM tb_post_image WHERE post_id = #{postId} ORDER BY sort ASC")
    List<PostImage> selectByPostId(@Param("postId") Long postId);

    @Select("SELECT url FROM tb_post_image WHERE post_id = #{postId} ORDER BY sort ASC")
    List<String> selectUrlsByPostId(@Param("postId") Long postId);

    /** 编辑帖子时重建图片列表 */
    @Delete("DELETE FROM tb_post_image WHERE post_id = #{postId}")
    int deleteByPostId(@Param("postId") Long postId);
}
