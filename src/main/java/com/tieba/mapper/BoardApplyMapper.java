package com.tieba.mapper;

import com.tieba.dto.vo.BoardApplyVO;
import com.tieba.entity.BoardApply;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 建吧申请表 Mapper（docs/01 第 4.4 / 6.1 节）。
 *
 * <p>UC65 审核通过是本系统最复杂的事务，其中第 2 步必须用
 * {@link #selectByIdForUpdate} 加行锁，防止两个管理员同时通过同一份申请。
 */
@Mapper
public interface BoardApplyMapper {

    @Insert("INSERT INTO tb_board_apply (applicant_id, board_name, board_desc, reason, status) "
            + "VALUES (#{applicantId}, #{boardName}, #{boardDesc}, #{reason}, 0)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(BoardApply apply);

    @Select("SELECT * FROM tb_board_apply WHERE id = #{id} AND is_deleted = 0")
    BoardApply selectById(@Param("id") Long id);

    /** ★ 加行锁，必须在事务内调用（UC65 / UC66） */
    @Select("SELECT * FROM tb_board_apply WHERE id = #{id} AND is_deleted = 0 FOR UPDATE")
    BoardApply selectByIdForUpdate(@Param("id") Long id);

    /** 同一用户是否已有同吧名的待审核申请（UC20 备选流 4a） */
    @Select("SELECT COUNT(*) FROM tb_board_apply WHERE applicant_id = #{applicantId} "
            + "AND board_name = #{boardName} AND status = 0 AND is_deleted = 0")
    int countPendingByUserAndName(@Param("applicantId") Long applicantId,
                                  @Param("boardName") String boardName);

    // ---------------- 我的申请（UC21） ----------------

    @Select("SELECT a.id, a.board_name, a.board_desc, a.reason, a.status, a.reject_reason, a.board_id, "
            + "       u.nickname AS applicantName, a.create_time, a.audit_time "
            + "FROM tb_board_apply a JOIN tb_user u ON u.id = a.applicant_id "
            + "WHERE a.applicant_id = #{applicantId} AND a.is_deleted = 0 "
            + "ORDER BY a.create_time DESC LIMIT #{offset}, #{size}")
    List<BoardApplyVO> selectMine(@Param("applicantId") Long applicantId,
                                  @Param("offset") int offset,
                                  @Param("size") int size);

    @Select("SELECT COUNT(*) FROM tb_board_apply WHERE applicant_id = #{applicantId} AND is_deleted = 0")
    long countMine(@Param("applicantId") Long applicantId);

    // ---------------- 管理员申请列表（UC64） ----------------

    /** 默认查待审核；按提交时间正序（先来先审） */
    @Select("<script>"
            + "SELECT a.id, a.board_name, a.board_desc, a.reason, a.status, a.reject_reason, a.board_id, "
            + "       u.nickname AS applicantName, a.create_time, a.audit_time "
            + "FROM tb_board_apply a JOIN tb_user u ON u.id = a.applicant_id "
            + "WHERE a.is_deleted = 0 "
            + "<if test='status != null'> AND a.status = #{status} </if>"
            + "ORDER BY a.status ASC, a.create_time ASC LIMIT #{offset}, #{size}"
            + "</script>")
    List<BoardApplyVO> selectAdminPage(@Param("status") Integer status,
                                       @Param("offset") int offset,
                                       @Param("size") int size);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_board_apply WHERE is_deleted = 0 "
            + "<if test='status != null'> AND status = #{status} </if>"
            + "</script>")
    long countAdminPage(@Param("status") Integer status);

    // ---------------- 审核写操作 ----------------

    @Update("UPDATE tb_board_apply SET status = 1, board_id = #{boardId}, audit_admin_id = #{adminId}, "
            + "audit_time = NOW() WHERE id = #{id} AND status = 0")
    int markApproved(@Param("id") Long id, @Param("boardId") Long boardId, @Param("adminId") Long adminId);

    @Update("UPDATE tb_board_apply SET status = 2, reject_reason = #{reason}, audit_admin_id = #{adminId}, "
            + "audit_time = NOW() WHERE id = #{id} AND status = 0")
    int markRejected(@Param("id") Long id, @Param("reason") String reason, @Param("adminId") Long adminId);
}
