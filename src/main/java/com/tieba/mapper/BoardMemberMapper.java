package com.tieba.mapper;

import com.tieba.entity.BoardMember;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 吧成员表 Mapper（docs/01 第 4.3 节）。
 *
 * <p><b>权限判定唯一入口：</b>{@link #selectRole} 走 {@code uk_board_user} 索引。
 * 吧主判定必须<b>带上 boardId</b>，否则会造成跨吧越权（见 docs/02 UC45 注意事项）。
 *
 * <p>本表用<b>物理删除</b>（取消关注即删行），因为唯一键 uk_board_user 不允许逻辑删除。
 */
@Mapper
public interface BoardMemberMapper {

    /** 取某用户在某吧的角色；无记录返回 null */
    @Select("SELECT role FROM tb_board_member WHERE board_id = #{boardId} AND user_id = #{userId}")
    String selectRole(@Param("boardId") Long boardId, @Param("userId") Long userId);

    @Select("SELECT * FROM tb_board_member WHERE board_id = #{boardId} AND user_id = #{userId}")
    BoardMember selectByBoardAndUser(@Param("boardId") Long boardId, @Param("userId") Long userId);

    @Select("SELECT * FROM tb_board_member WHERE board_id = #{boardId} AND role = 'owner' LIMIT 1")
    BoardMember selectOwner(@Param("boardId") Long boardId);

    @Select("SELECT COUNT(*) FROM tb_board_member WHERE board_id = #{boardId} AND role = 'owner'")
    int countOwner(@Param("boardId") Long boardId);

    @Insert("INSERT INTO tb_board_member (board_id, user_id, role) VALUES (#{boardId}, #{userId}, #{role})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(BoardMember member);

    /** 关注（UC18）：已存在则什么都不做（幂等） */
    @Insert("INSERT INTO tb_board_member (board_id, user_id, role) VALUES (#{boardId}, #{userId}, 'member') "
            + "ON DUPLICATE KEY UPDATE role = role")
    int insertMemberIgnoreDup(@Param("boardId") Long boardId, @Param("userId") Long userId);

    /**
     * 设为吧主（UC62 / UC65）。
     *
     * <p><b>关键：</b>该用户可能早已关注该吧（表中已有 role='member' 的行），
     * 此时必须 UPDATE 而不能 INSERT，否则会撞 uk_board_user。
     * 用 ON DUPLICATE KEY UPDATE 一条语句同时覆盖两种情况。
     */
    @Insert("INSERT INTO tb_board_member (board_id, user_id, role) VALUES (#{boardId}, #{userId}, 'owner') "
            + "ON DUPLICATE KEY UPDATE role = 'owner'")
    int upsertOwner(@Param("boardId") Long boardId, @Param("userId") Long userId);

    /** 撤销吧主（UC63）：降为普通成员，不删行 */
    @Update("UPDATE tb_board_member SET role = 'member' WHERE board_id = #{boardId} AND user_id = #{userId} "
            + "AND role = 'owner'")
    int demoteOwner(@Param("boardId") Long boardId, @Param("userId") Long userId);

    /** 取消关注：物理删除（UC19） */
    @Delete("DELETE FROM tb_board_member WHERE board_id = #{boardId} AND user_id = #{userId}")
    int delete(@Param("boardId") Long boardId, @Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM tb_board_member WHERE board_id = #{boardId}")
    int countMembers(@Param("boardId") Long boardId);

    @Select("SELECT board_id FROM tb_board_member WHERE user_id = #{userId}")
    List<Long> selectBoardIdsByUser(@Param("userId") Long userId);
}
