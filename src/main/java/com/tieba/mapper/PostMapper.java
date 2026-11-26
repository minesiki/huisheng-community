package com.tieba.mapper;

import com.tieba.dto.vo.PostDetailVO;
import com.tieba.dto.vo.PostListVO;
import com.tieba.entity.Post;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 帖子表 Mapper（docs/01 第 4.5 / 5.1 节）。
 *
 * <p>列表查询统一遵守两条约定：
 * <ol>
 *   <li>带 {@code is_deleted = 0}（否则索引退化，且逻辑删除的帖子会漏出来）</li>
 *   <li>置顶帖永远排最前：{@code ORDER BY p.is_top DESC, ...}（docs/00 第 5 节）</li>
 * </ol>
 *
 * <p>列表只返回 <b>摘要</b>（{@code LEFT(content,100)}），不返回完整正文，避免响应体暴涨。
 */
@Mapper
public interface PostMapper {

    // ---------------- 基础 ----------------

    @Select("SELECT * FROM tb_post WHERE id = #{id} AND is_deleted = 0")
    Post selectById(@Param("id") Long id);

    /** 管理员视角：包含已逻辑删除的帖子（UC67 / UC70） */
    @Select("SELECT * FROM tb_post WHERE id = #{id}")
    Post selectByIdIncludeDeleted(@Param("id") Long id);

    @Insert("INSERT INTO tb_post (board_id, user_id, title, content, view_count, like_count, dislike_count, "
            + "reply_count, collect_count, is_top, is_essence) "
            + "VALUES (#{boardId}, #{userId}, #{title}, #{content}, 0, 0, 0, 0, 0, 0, 0)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Post post);

    @Update("UPDATE tb_post SET title = #{title}, content = #{content} "
            + "WHERE id = #{id} AND is_deleted = 0")
    int updateContent(Post post);

    @Update("UPDATE tb_post SET is_deleted = 1 WHERE id = #{id} AND is_deleted = 0")
    int logicalDelete(@Param("id") Long id);

    @Update("UPDATE tb_post SET is_deleted = 0 WHERE id = #{id} AND is_deleted = 1")
    int restore(@Param("id") Long id);

    @Update("UPDATE tb_post SET is_essence = #{value} WHERE id = #{id} AND is_deleted = 0")
    int updateEssence(@Param("id") Long id, @Param("value") int value);

    @Update("UPDATE tb_post SET is_top = #{value} WHERE id = #{id} AND is_deleted = 0")
    int updateTop(@Param("id") Long id, @Param("value") int value);

    /**
     * ★ 楼层号并发的关键一步（docs/01 第 6.2 节）。
     *
     * <p>必须先 {@code UPDATE ... SET reply_count = reply_count + 1} 拿行锁，再读取新值作为楼层号。
     * 返回影响行数：<b>0 表示帖子不存在或已被删除</b>，调用方必须判断并回滚。
     */
    @Update("UPDATE tb_post SET reply_count = reply_count + 1, last_reply_time = NOW() "
            + "WHERE id = #{id} AND is_deleted = 0")
    int incrReplyCount(@Param("id") Long id);

    @Select("SELECT reply_count FROM tb_post WHERE id = #{id}")
    int selectReplyCount(@Param("id") Long id);

    @Update("UPDATE tb_post SET reply_count = GREATEST(reply_count - 1, 0) WHERE id = #{id}")
    int decrReplyCount(@Param("id") Long id);

    @Update("UPDATE tb_post SET like_count = GREATEST(like_count + #{delta}, 0) "
            + "WHERE id = #{id} AND is_deleted = 0")
    int incrLikeCount(@Param("id") Long id, @Param("delta") int delta);

    @Update("UPDATE tb_post SET dislike_count = GREATEST(dislike_count + #{delta}, 0) "
            + "WHERE id = #{id} AND is_deleted = 0")
    int incrDislikeCount(@Param("id") Long id, @Param("delta") int delta);

    @Update("UPDATE tb_post SET collect_count = GREATEST(collect_count + #{delta}, 0) "
            + "WHERE id = #{id} AND is_deleted = 0")
    int incrCollectCount(@Param("id") Long id, @Param("delta") int delta);

    /** 浏览量批量回写（docs/01 第 6.4 节），由定时任务调用 */
    @Update("UPDATE tb_post SET view_count = view_count + #{delta} WHERE id = #{id}")
    int addViewCount(@Param("id") Long id, @Param("delta") long delta);

    @Update("UPDATE tb_post SET view_count = view_count + 1 WHERE id = #{id} AND is_deleted = 0")
    int incrViewCountDirect(@Param("id") Long id);

    // ---------------- 帖子列表（UC03 / UC04） ----------------

    @Select("<script>"
            + "SELECT p.id, p.board_id, LEFT(p.content, 100) AS summary, p.title, "
            + "       p.view_count, p.reply_count, p.like_count, p.is_top, p.is_essence, "
            + "       p.user_id AS authorId, p.last_reply_time, p.create_time, "
            + "       b.name AS boardName, u.nickname AS authorName, u.avatar AS authorAvatar, "
            + "       EXISTS(SELECT 1 FROM tb_post_image i WHERE i.post_id = p.id) AS hasImage "
            + "FROM tb_post p "
            + "JOIN tb_board b ON b.id = p.board_id "
            + "JOIN tb_user u ON u.id = p.user_id "
            + "WHERE p.board_id = #{boardId} AND p.is_deleted = 0 "
            + "<if test=\"sort == 'essence'\"> AND p.is_essence = 1 </if>"
            + "<choose>"
            + "  <when test=\"sort == 'hot'\">ORDER BY p.is_top DESC, p.reply_count DESC, p.id DESC</when>"
            + "  <otherwise>ORDER BY p.is_top DESC, p.create_time DESC, p.id DESC</otherwise>"
            + "</choose>"
            + " LIMIT #{offset}, #{size}"
            + "</script>")
    List<PostListVO> selectPage(@Param("boardId") Long boardId,
                                @Param("sort") String sort,
                                @Param("offset") int offset,
                                @Param("size") int size);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_post p WHERE p.board_id = #{boardId} AND p.is_deleted = 0 "
            + "<if test=\"sort == 'essence'\"> AND p.is_essence = 1 </if>"
            + "</script>")
    long countPage(@Param("boardId") Long boardId, @Param("sort") String sort);

    /** 帖子详情（UC06）：当前用户的互动状态由 Service 另行查询填充 */
    @Select("SELECT p.id, p.board_id, p.title, p.content, "
            + "       p.view_count, p.reply_count, p.like_count, p.is_top, p.is_essence, "
            + "       p.user_id AS authorId, p.last_reply_time, p.create_time, "
            + "       b.name AS boardName, u.nickname AS authorName, u.avatar AS authorAvatar, "
            + "       EXISTS(SELECT 1 FROM tb_post_image i WHERE i.post_id = p.id) AS hasImage "
            + "FROM tb_post p "
            + "JOIN tb_board b ON b.id = p.board_id "
            + "JOIN tb_user u ON u.id = p.user_id "
            + "WHERE p.id = #{id} AND p.is_deleted = 0")
    PostDetailVO selectDetail(@Param("id") Long id);

    // ---------------- 搜索（UC05） ----------------

    @Select("<script>"
            + "SELECT p.id, p.board_id, LEFT(p.content, 100) AS summary, p.title, "
            + "       p.view_count, p.reply_count, p.like_count, p.is_top, p.is_essence, "
            + "       p.user_id AS authorId, p.last_reply_time, p.create_time, "
            + "       b.name AS boardName, u.nickname AS authorName, u.avatar AS authorAvatar, "
            + "       EXISTS(SELECT 1 FROM tb_post_image i WHERE i.post_id = p.id) AS hasImage "
            + "FROM tb_post p "
            + "JOIN tb_board b ON b.id = p.board_id "
            + "JOIN tb_user u ON u.id = p.user_id "
            + "WHERE p.is_deleted = 0 AND b.is_deleted = 0 "
            + "  AND (p.title LIKE CONCAT('%', #{keyword}, '%') "
            + "       OR p.content LIKE CONCAT('%', #{keyword}, '%')) "
            + "ORDER BY p.is_top DESC, p.create_time DESC "
            + "LIMIT #{offset}, #{size}"
            + "</script>")
    List<PostListVO> search(@Param("keyword") String keyword,
                            @Param("offset") int offset,
                            @Param("size") int size);

    @Select("SELECT COUNT(*) FROM tb_post p JOIN tb_board b ON b.id = p.board_id "
            + "WHERE p.is_deleted = 0 AND b.is_deleted = 0 "
            + "AND (p.title LIKE CONCAT('%', #{keyword}, '%') OR p.content LIKE CONCAT('%', #{keyword}, '%'))")
    long countSearch(@Param("keyword") String keyword);

    // ---------------- 我的发帖（UC13） ----------------

    @Select("SELECT p.id, p.board_id, LEFT(p.content, 100) AS summary, p.title, "
            + "       p.view_count, p.reply_count, p.like_count, p.is_top, p.is_essence, "
            + "       p.user_id AS authorId, p.last_reply_time, p.create_time, "
            + "       b.name AS boardName, u.nickname AS authorName, u.avatar AS authorAvatar "
            + "FROM tb_post p JOIN tb_board b ON b.id = p.board_id JOIN tb_user u ON u.id = p.user_id "
            + "WHERE p.user_id = #{userId} AND p.is_deleted = 0 "
            + "ORDER BY p.create_time DESC LIMIT #{offset}, #{size}")
    List<PostListVO> selectMine(@Param("userId") Long userId,
                                @Param("offset") int offset,
                                @Param("size") int size);

    @Select("SELECT COUNT(*) FROM tb_post WHERE user_id = #{userId} AND is_deleted = 0")
    long countMine(@Param("userId") Long userId);

    // ---------------- 后台帖子管理（UC67 / UC68） ----------------

    /** 后台列表包含已删除的帖子（用 isDeleted 字段标记），便于 UC70 恢复 */
    @Select("<script>"
            + "SELECT p.id, p.board_id, p.title, p.view_count, p.reply_count, p.like_count, "
            + "       p.is_top, p.is_essence, p.is_deleted AS isDeleted, p.create_time, "
            + "       p.user_id AS authorId, "
            + "       b.name AS boardName, u.nickname AS authorName "
            + "FROM tb_post p "
            + "JOIN tb_board b ON b.id = p.board_id "
            + "JOIN tb_user u ON u.id = p.user_id "
            + "WHERE 1 = 1 "
            + "<if test='boardId != null'> AND p.board_id = #{boardId} </if>"
            + "<if test='userId != null'> AND p.user_id = #{userId} </if>"
            + "<if test='keyword != null and keyword != \"\"'> AND p.title LIKE CONCAT('%', #{keyword}, '%') </if>"
            + "<if test='isDeleted != null'> AND p.is_deleted = #{isDeleted} </if>"
            + "ORDER BY p.id DESC LIMIT #{offset}, #{size}"
            + "</script>")
    List<PostListVO> selectAdminPage(@Param("boardId") Long boardId,
                                     @Param("userId") Long userId,
                                     @Param("keyword") String keyword,
                                     @Param("isDeleted") Integer isDeleted,
                                     @Param("offset") int offset,
                                     @Param("size") int size);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_post p WHERE 1 = 1 "
            + "<if test='boardId != null'> AND p.board_id = #{boardId} </if>"
            + "<if test='userId != null'> AND p.user_id = #{userId} </if>"
            + "<if test='keyword != null and keyword != \"\"'> AND p.title LIKE CONCAT('%', #{keyword}, '%') </if>"
            + "<if test='isDeleted != null'> AND p.is_deleted = #{isDeleted} </if>"
            + "</script>")
    long countAdminPage(@Param("boardId") Long boardId,
                        @Param("userId") Long userId,
                        @Param("keyword") String keyword,
                        @Param("isDeleted") Integer isDeleted);

    // ---------------- 统计 ----------------

    @Select("SELECT COUNT(*) FROM tb_post WHERE is_deleted = 0")
    int countAll();

    @Select("SELECT COUNT(*) FROM tb_post WHERE is_deleted = 0 AND create_time >= #{since}")
    int countNewSince(@Param("since") LocalDateTime since);

    @Select("SELECT COUNT(*) FROM tb_post WHERE board_id = #{boardId} AND is_deleted = 0 AND is_top = 1")
    int countTopByBoard(@Param("boardId") Long boardId);

    /** 当日活跃用户（发帖侧），UC82 兜底数据源 */
    @Select("SELECT DISTINCT user_id FROM tb_post WHERE create_time >= #{since} AND is_deleted = 0")
    List<Long> selectActiveUserIdsSince(@Param("since") LocalDateTime since);
}
