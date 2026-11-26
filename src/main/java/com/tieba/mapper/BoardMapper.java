package com.tieba.mapper;

import com.tieba.dto.vo.BoardVO;
import com.tieba.entity.Board;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 吧表 Mapper（docs/01 第 4.2 / 5.1 节）。
 *
 * <p>吧主不在本表冗余存储，{@code ownerName} 通过 LEFT JOIN
 * {@code tb_board_member(role='owner')} + {@code tb_user} 得到。
 *
 * <p>{@code followed} / {@code currentUserRole} 依赖当前登录用户，通过 LEFT JOIN 一次查出，
 * 未登录时传 {@code userId = null}，结果自然是 0 / null（见 docs/00 第 3 节游客场景规则）。
 */
@Mapper
public interface BoardMapper {

    @Select("SELECT * FROM tb_board WHERE id = #{id} AND is_deleted = 0")
    Board selectById(@Param("id") Long id);

    /**
     * 加行锁读取吧记录，必须在事务内调用。
     *
     * <p>用于 UC62 任命吧主：先锁住吧行，再做"是否已有吧主"的存在性检查，
     * 使并发的第二次任命被迫串行等待（避免 check-then-act 竞态，见 docs/01 第 6.5.1 节）。
     */
    @Select("SELECT * FROM tb_board WHERE id = #{id} AND is_deleted = 0 FOR UPDATE")
    Board selectByIdForUpdate(@Param("id") Long id);

    @Select("SELECT * FROM tb_board WHERE name = #{name} AND is_deleted = 0")
    Board selectByName(@Param("name") String name);

    /** 用于 UC65 建吧申请通过时校验吧名占用 */
    @Select("SELECT COUNT(*) FROM tb_board WHERE name = #{name} AND is_deleted = 0")
    int countByName(@Param("name") String name);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_board WHERE name = #{name} AND is_deleted = 0 "
            + "<if test='excludeId != null'> AND id != #{excludeId} </if>"
            + "</script>")
    int countByNameExclude(@Param("name") String name, @Param("excludeId") Long excludeId);

    // ---------------- 吧列表 / 详情 ----------------

    /**
     * 吧列表（UC01）：sort = hot（成员数倒序，默认）/ name（吧名升序）。
     *
     * <p>{@code keyword} 可选：按<b>吧名或简介</b>模糊匹配，用于「搜索兴趣吧」。
     * 注意这是<b>对列表做筛选</b>，不是独立搜索接口 —— 因此不会写入 {@code tb_search_log}，
     * 也就不会影响热搜榜（热搜只统计帖子搜索）。
     */
    @Select("<script>"
            + "SELECT b.id, b.name, b.description, b.avatar, b.post_count, b.member_count, "
            + "       ou.nickname AS ownerName, "
            + "       CASE WHEN bm.id IS NULL THEN 0 ELSE 1 END AS followed, "
            + "       bm.role AS currentUserRole "
            + "FROM tb_board b "
            + "LEFT JOIN tb_board_member om ON om.board_id = b.id AND om.role = 'owner' "
            + "LEFT JOIN tb_user ou ON ou.id = om.user_id AND ou.is_deleted = 0 "
            + "LEFT JOIN tb_board_member bm ON bm.board_id = b.id AND bm.user_id = #{userId} "
            + "WHERE b.is_deleted = 0 AND b.status = 1 "
            + "<if test=\"keyword != null and keyword != ''\">"
            + "  AND (b.name LIKE CONCAT('%', #{keyword}, '%') "
            + "       OR b.description LIKE CONCAT('%', #{keyword}, '%')) "
            + "</if>"
            + "<choose>"
            + "  <when test=\"sort == 'name'\">ORDER BY b.name ASC</when>"
            + "  <otherwise>ORDER BY b.member_count DESC, b.id ASC</otherwise>"
            + "</choose>"
            + " LIMIT #{offset}, #{size}"
            + "</script>")
    List<BoardVO> selectPage(@Param("sort") String sort,
                             @Param("keyword") String keyword,
                             @Param("offset") int offset,
                             @Param("size") int size,
                             @Param("userId") Long userId);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_board WHERE is_deleted = 0 AND status = 1 "
            + "<if test=\"keyword != null and keyword != ''\">"
            + "  AND (name LIKE CONCAT('%', #{keyword}, '%') "
            + "       OR description LIKE CONCAT('%', #{keyword}, '%')) "
            + "</if>"
            + "</script>")
    long countPage(@Param("keyword") String keyword);

    /** 吧详情（UC02）：新增字段 notice，其余同上 */
    @Select("SELECT b.id, b.name, b.description, b.avatar, b.notice, b.post_count, b.member_count, "
            + "       ou.nickname AS ownerName, "
            + "       CASE WHEN bm.id IS NULL THEN 0 ELSE 1 END AS followed, "
            + "       bm.role AS currentUserRole "
            + "FROM tb_board b "
            + "LEFT JOIN tb_board_member om ON om.board_id = b.id AND om.role = 'owner' "
            + "LEFT JOIN tb_user ou ON ou.id = om.user_id AND ou.is_deleted = 0 "
            + "LEFT JOIN tb_board_member bm ON bm.board_id = b.id AND bm.user_id = #{userId} "
            + "WHERE b.id = #{id} AND b.is_deleted = 0")
    BoardVO selectDetail(@Param("id") Long id, @Param("userId") Long userId);

    // ---------------- 写操作 ----------------

    @Insert("INSERT INTO tb_board (name, description, avatar, notice, post_count, member_count, status) "
            + "VALUES (#{name}, #{description}, #{avatar}, #{notice}, 0, 0, 1)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Board board);

    @Update("UPDATE tb_board SET description = #{description}, avatar = #{avatar} "
            + "WHERE id = #{id} AND is_deleted = 0")
    int updateProfile(Board board);

    @Update("UPDATE tb_board SET notice = #{notice} WHERE id = #{id} AND is_deleted = 0")
    int updateNotice(@Param("id") Long id, @Param("notice") String notice);

    /** 管理员编辑吧（UC60）：可改吧名、简介、状态 */
    @Update("UPDATE tb_board SET name = #{name}, description = #{description}, status = #{status} "
            + "WHERE id = #{id} AND is_deleted = 0")
    int updateByAdmin(Board board);

    @Update("UPDATE tb_board SET is_deleted = 1 WHERE id = #{id} AND is_deleted = 0")
    int logicalDelete(@Param("id") Long id);

    /**
     * 计数递增/递减。delta 可正可负；用 GREATEST 兜底避免减成负数
     * （计数字段本身是有符号 INT，见 docs/01 第 1.1 节）。
     */
    @Update("UPDATE tb_board SET post_count = GREATEST(post_count + #{delta}, 0) "
            + "WHERE id = #{id} AND is_deleted = 0")
    int incrPostCount(@Param("id") Long id, @Param("delta") int delta);

    @Update("UPDATE tb_board SET member_count = GREATEST(member_count + #{delta}, 0) "
            + "WHERE id = #{id} AND is_deleted = 0")
    int incrMemberCount(@Param("id") Long id, @Param("delta") int delta);

    /** 重建冗余计数（用于批量删除后的校准） */
    @Update("UPDATE tb_board SET post_count = (SELECT COUNT(*) FROM tb_post p "
            + "WHERE p.board_id = tb_board.id AND p.is_deleted = 0) WHERE id = #{id}")
    int refreshPostCount(@Param("id") Long id);

    // ---------------- 我的关注（UC16） ----------------

    @Select("SELECT b.id, b.name, b.description, b.avatar, b.post_count, b.member_count, "
            + "       1 AS followed, bm.role AS currentUserRole "
            + "FROM tb_board_member bm "
            + "JOIN tb_board b ON b.id = bm.board_id AND b.is_deleted = 0 "
            + "WHERE bm.user_id = #{userId} "
            + "ORDER BY bm.create_time DESC LIMIT #{offset}, #{size}")
    List<BoardVO> selectMyBoards(@Param("userId") Long userId,
                                 @Param("offset") int offset,
                                 @Param("size") int size);

    @Select("SELECT COUNT(*) FROM tb_board_member bm JOIN tb_board b ON b.id = bm.board_id AND b.is_deleted = 0 "
            + "WHERE bm.user_id = #{userId}")
    long countMyBoards(@Param("userId") Long userId);

    // ---------------- 统计 ----------------

    @Select("SELECT COUNT(*) FROM tb_board WHERE is_deleted = 0")
    int countAll();

    /** 后台吧列表（UC58） */
    @Select("SELECT id, name, description, avatar, notice, post_count, member_count, status "
            + "FROM tb_board WHERE is_deleted = 0 ORDER BY id DESC LIMIT #{offset}, #{size}")
    List<Board> selectAdminPage(@Param("offset") int offset, @Param("size") int size);

    @Select("SELECT COUNT(*) FROM tb_board WHERE is_deleted = 0")
    long countAdminPage();

    /** 近 N 日本吧发帖趋势（UC49），返回 date/count 两列 */
    @Select("SELECT DATE(create_time) AS date, COUNT(*) AS count FROM tb_post "
            + "WHERE board_id = #{boardId} AND is_deleted = 0 AND create_time >= #{since} "
            + "GROUP BY DATE(create_time) ORDER BY date ASC")
    List<java.util.Map<String, Object>> selectBoardTrend(@Param("boardId") Long boardId,
                                                         @Param("since") java.time.LocalDateTime since);

    @Select("SELECT COUNT(*) FROM tb_post WHERE board_id = #{boardId} AND is_deleted = 0 "
            + "AND create_time >= #{since}")
    int countTodayPosts(@Param("boardId") Long boardId,
                        @Param("since") java.time.LocalDateTime since);
}
