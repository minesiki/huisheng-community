package com.tieba.mapper;

import com.tieba.dto.vo.ReplyVO;
import com.tieba.entity.Reply;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 回复表 Mapper（docs/01 第 4.7 / 5.1 节）。
 *
 * <p><b>数据不变式：</b>{@code parent_id} 只允许是 0 或一个一级回复的 ID。
 * 服务端写入前必须把二级回复 ID 上溯到其一级父级（见 01 第 4.7 节）。
 *
 * <p>{@code liked} / {@code isOwner} 依赖当前登录用户，通过 LEFT JOIN 一次查出；
 * 传 {@code currentUserId = null} 时自然得到 0（游客场景，见 docs/00 第 3 节）。
 */
@Mapper
public interface ReplyMapper {

    @Insert("INSERT INTO tb_reply (post_id, user_id, parent_id, reply_to_user_id, floor_no, content, "
            + "like_count, dislike_count) "
            + "VALUES (#{postId}, #{userId}, #{parentId}, #{replyToUserId}, #{floorNo}, #{content}, 0, 0)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Reply reply);

    @Select("SELECT * FROM tb_reply WHERE id = #{id} AND is_deleted = 0")
    Reply selectById(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM tb_reply WHERE id = #{id}")
    int countByIdIncludingDeleted(@Param("id") Long id);

    @Update("UPDATE tb_reply SET is_deleted = 1 WHERE id = #{id} AND is_deleted = 0")
    int logicalDelete(@Param("id") Long id);

    @Update("UPDATE tb_reply SET like_count = GREATEST(like_count + #{delta}, 0) WHERE id = #{id}")
    int incrLikeCount(@Param("id") Long id, @Param("delta") int delta);

    // ---------------- 一级回复列表（UC06） ----------------

    /**
     * 一级回复列表（UC06）。
     *
     * <p>{@code sort} 两种取值（由服务层规范化后传入）：
     * <ul>
     *   <li>{@code floor} —— 默认，按楼层正序（"第 N 楼"的语义）</li>
     *   <li>{@code hot}   —— 按点赞数倒序，点赞数相同时仍按楼层正序（保证顺序稳定、分页不错乱）</li>
     * </ul>
     * 动态标签必须包在 {@code <script>} 里，否则 {@code <when>} 会被当作普通 SQL 发给 MySQL。
     */
    @Select("<script>"
            + "SELECT r.id, r.post_id, r.parent_id, r.floor_no, r.user_id, r.reply_to_user_id, r.content, "
            + "       r.like_count, r.create_time, "
            + "       u.nickname AS userName, u.avatar AS userAvatar, "
            + "       ru.nickname AS replyToUserName, "
            + "       CASE WHEN rl.id IS NULL THEN 0 ELSE 1 END AS liked, "
            + "       CASE WHEN r.user_id = #{currentUserId} THEN 1 ELSE 0 END AS isOwner "
            + "FROM tb_reply r "
            + "JOIN tb_user u ON u.id = r.user_id "
            + "LEFT JOIN tb_user ru ON ru.id = r.reply_to_user_id "
            + "LEFT JOIN tb_reply_like rl ON rl.reply_id = r.id AND rl.user_id = #{currentUserId} "
            + "WHERE r.post_id = #{postId} AND r.parent_id = 0 AND r.is_deleted = 0 "
            + "<choose>"
            + "  <when test=\"sort == 'hot'\">ORDER BY r.like_count DESC, r.floor_no ASC</when>"
            + "  <otherwise>ORDER BY r.floor_no ASC</otherwise>"
            + "</choose>"
            + " LIMIT #{offset}, #{size}"
            + "</script>")
    List<ReplyVO> selectPage(@Param("postId") Long postId,
                             @Param("currentUserId") Long currentUserId,
                             @Param("sort") String sort,
                             @Param("offset") int offset,
                             @Param("size") int size);

    @Select("SELECT COUNT(*) FROM tb_reply WHERE post_id = #{postId} AND parent_id = 0 AND is_deleted = 0")
    long countPage(@Param("postId") Long postId);

    /** 楼中楼列表（按时间正序，不分页）。楼中楼不占楼层，floorNo 统一返回 null */
    @Select("SELECT r.id, r.post_id, r.parent_id, "
            + "       CASE WHEN r.parent_id = 0 THEN r.floor_no END AS floorNo, "
            + "       r.user_id, r.reply_to_user_id, r.content, "
            + "       r.like_count, r.create_time, "
            + "       u.nickname AS userName, u.avatar AS userAvatar, "
            + "       ru.nickname AS replyToUserName, "
            + "       CASE WHEN rl.id IS NULL THEN 0 ELSE 1 END AS liked, "
            + "       CASE WHEN r.user_id = #{currentUserId} THEN 1 ELSE 0 END AS isOwner "
            + "FROM tb_reply r "
            + "JOIN tb_user u ON u.id = r.user_id "
            + "LEFT JOIN tb_user ru ON ru.id = r.reply_to_user_id "
            + "LEFT JOIN tb_reply_like rl ON rl.reply_id = r.id AND rl.user_id = #{currentUserId} "
            + "WHERE r.parent_id = #{parentId} AND r.is_deleted = 0 "
            + "ORDER BY r.create_time ASC LIMIT 50")
    List<ReplyVO> selectChildren(@Param("parentId") Long parentId,
                                 @Param("currentUserId") Long currentUserId);

    // ---------------- 我的回复（UC14） ----------------

    @Select("SELECT r.id, r.post_id, r.parent_id, r.floor_no, r.user_id, r.content, r.like_count, "
            + "       r.create_time, u.nickname AS userName, u.avatar AS userAvatar, "
            + "       p.title AS postTitle "
            + "FROM tb_reply r "
            + "JOIN tb_user u ON u.id = r.user_id "
            + "JOIN tb_post p ON p.id = r.post_id "
            + "WHERE r.user_id = #{userId} AND r.is_deleted = 0 AND p.is_deleted = 0 "
            + "ORDER BY r.create_time DESC LIMIT #{offset}, #{size}")
    List<ReplyVO> selectMine(@Param("userId") Long userId,
                             @Param("offset") int offset,
                             @Param("size") int size);

    @Select("SELECT COUNT(*) FROM tb_reply r JOIN tb_post p ON p.id = r.post_id "
            + "WHERE r.user_id = #{userId} AND r.is_deleted = 0 AND p.is_deleted = 0")
    long countMine(@Param("userId") Long userId);

    // ---------------- 后台回复管理（UC72 / UC73） ----------------

    @Select("<script>"
            + "SELECT r.id, r.post_id, r.parent_id, r.floor_no, r.user_id, r.content, r.like_count, "
            + "       r.is_deleted AS isDeleted, r.create_time, "
            + "       u.nickname AS userName, p.title AS postTitle "
            + "FROM tb_reply r "
            + "JOIN tb_user u ON u.id = r.user_id "
            + "JOIN tb_post p ON p.id = r.post_id "
            + "WHERE 1 = 1 "
            + "<if test='postId != null'> AND r.post_id = #{postId} </if>"
            + "<if test='isDeleted != null'> AND r.is_deleted = #{isDeleted} </if>"
            + "ORDER BY r.id DESC LIMIT #{offset}, #{size}"
            + "</script>")
    List<ReplyVO> selectAdminPage(@Param("postId") Long postId,
                                  @Param("isDeleted") Integer isDeleted,
                                  @Param("offset") int offset,
                                  @Param("size") int size);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_reply r WHERE 1 = 1 "
            + "<if test='postId != null'> AND r.post_id = #{postId} </if>"
            + "<if test='isDeleted != null'> AND r.is_deleted = #{isDeleted} </if>"
            + "</script>")
    long countAdminPage(@Param("postId") Long postId, @Param("isDeleted") Integer isDeleted);

    // ---------------- 统计 ----------------

    @Select("SELECT COUNT(*) FROM tb_reply WHERE is_deleted = 0")
    int countAll();

    @Select("SELECT COUNT(*) FROM tb_reply WHERE is_deleted = 0 AND create_time >= #{since}")
    int countNewSince(@Param("since") LocalDateTime since);

    /** 当日活跃用户（回复侧），UC82 兜底数据源 */
    @Select("SELECT DISTINCT user_id FROM tb_reply WHERE create_time >= #{since} AND is_deleted = 0")
    List<Long> selectActiveUserIdsSince(@Param("since") LocalDateTime since);

    /** 删除帖子时连带逻辑删除其全部回复 */
    @Update("UPDATE tb_reply SET is_deleted = 1 WHERE post_id = #{postId} AND is_deleted = 0")
    int logicalDeleteByPost(@Param("postId") Long postId);
}
