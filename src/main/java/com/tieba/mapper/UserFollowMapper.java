package com.tieba.mapper;

import com.tieba.dto.vo.FollowingUserVO;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 用户关注 Mapper（UC84 / UC85 / UC86）。
 *
 * <p><b>幂等怎么做到的：</b>靠 {@code uk_user_target} 唯一键。
 * 关注用 {@code INSERT IGNORE}，重复关注不报错、也不会产生第二行；
 * 取消关注直接 {@code DELETE}，本来就没关注时影响行数为 0 同样不报错。
 * 这样业务层不必"先查再写"，省掉一次往返，也天然抗并发。
 */
@Mapper
public interface UserFollowMapper {

    /** 关注（幂等）：返回 0 表示原本就已关注 */
    @Insert("INSERT IGNORE INTO tb_user_follow (user_id, target_user_id) "
            + "VALUES (#{userId}, #{targetUserId})")
    int insertIgnore(@Param("userId") Long userId, @Param("targetUserId") Long targetUserId);

    /** 取消关注（幂等）：返回 0 表示原本就没关注 */
    @Delete("DELETE FROM tb_user_follow WHERE user_id = #{userId} AND target_user_id = #{targetUserId}")
    int delete(@Param("userId") Long userId, @Param("targetUserId") Long targetUserId);

    /** 我是否关注了 TA（0/1） */
    @Select("SELECT COUNT(*) FROM tb_user_follow "
            + "WHERE user_id = #{userId} AND target_user_id = #{targetUserId}")
    int exists(@Param("userId") Long userId, @Param("targetUserId") Long targetUserId);

    /** 粉丝数：有多少人关注了我 */
    @Select("SELECT COUNT(*) FROM tb_user_follow WHERE target_user_id = #{userId}")
    int countFollowers(@Param("userId") Long userId);

    /** 关注数：我关注了多少人 */
    @Select("SELECT COUNT(*) FROM tb_user_follow WHERE user_id = #{userId}")
    int countFollowing(@Param("userId") Long userId);

    /**
     * 我关注的人（分页）。
     *
     * <p>{@code keyword} 由服务层把空白串规范成 {@code null}，所以这里只判 null——
     * 不在 OGNL 里比较空字符串，少一类踩坑点。
     * 排序用 {@code create_time DESC, id DESC}：时间相同的两条也有稳定顺序，分页不会错乱。
     */
    @Select("<script>"
            + "SELECT u.id, u.username, u.nickname, u.avatar, u.signature "
            + "FROM tb_user_follow f JOIN tb_user u ON u.id = f.target_user_id "
            + "WHERE f.user_id = #{userId} AND u.is_deleted = 0 "
            + "<if test='keyword != null'>"
            + "  AND (u.nickname LIKE CONCAT('%', #{keyword}, '%') "
            + "    OR u.username LIKE CONCAT('%', #{keyword}, '%') "
            + "    OR u.signature LIKE CONCAT('%', #{keyword}, '%')) "
            + "</if>"
            + "ORDER BY f.create_time DESC, f.id DESC "
            + "LIMIT #{offset}, #{size}"
            + "</script>")
    List<FollowingUserVO> selectFollowing(@Param("userId") Long userId,
                                          @Param("keyword") String keyword,
                                          @Param("offset") int offset,
                                          @Param("size") int size);

    /** 我关注的人总数（与上一条的过滤条件必须保持一致，否则分页页数会算错） */
    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_user_follow f JOIN tb_user u ON u.id = f.target_user_id "
            + "WHERE f.user_id = #{userId} AND u.is_deleted = 0 "
            + "<if test='keyword != null'>"
            + "  AND (u.nickname LIKE CONCAT('%', #{keyword}, '%') "
            + "    OR u.username LIKE CONCAT('%', #{keyword}, '%') "
            + "    OR u.signature LIKE CONCAT('%', #{keyword}, '%')) "
            + "</if>"
            + "</script>")
    int countFollowingWithKeyword(@Param("userId") Long userId, @Param("keyword") String keyword);
}
