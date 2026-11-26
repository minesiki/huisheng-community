package com.tieba.mapper;

import com.tieba.dto.vo.ReportVO;
import com.tieba.entity.Report;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 举报表 Mapper（docs/01 第 4.12 节）。
 *
 * <p><b>注意：{@code status} 的 1 = 举报成立</b>，与 tb_board_apply 的 1 = 已通过语义相反
 * （见 01 第 4.4 节警告）。
 *
 * <p>{@code board_id} 冗余存储，吧主筛"本吧举报"时不必联表反查被举报对象属于哪个吧。
 */
@Mapper
public interface ReportMapper {

    @Insert("INSERT INTO tb_report (reporter_id, target_type, target_id, board_id, reason, status) "
            + "VALUES (#{reporterId}, #{targetType}, #{targetId}, #{boardId}, #{reason}, 0)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Report report);

    @Select("SELECT * FROM tb_report WHERE id = #{id} AND is_deleted = 0")
    Report selectById(@Param("id") Long id);

    /** 防止同一用户重复举报同一内容（UC40 备选流 4a） */
    @Select("SELECT COUNT(*) FROM tb_report WHERE reporter_id = #{reporterId} "
            + "AND target_type = #{targetType} AND target_id = #{targetId} AND is_deleted = 0")
    int countByReporterAndTarget(@Param("reporterId") Long reporterId,
                                 @Param("targetType") Integer targetType,
                                 @Param("targetId") Long targetId);

    // ---------------- 吧主视角（UC48） ----------------

    /** 吧主只能看到 board_id 属于本吧的举报 */
    @Select("<script>"
            + "SELECT r.id, r.target_type, r.target_id, r.reason, r.status, r.handle_remark, r.create_time, "
            + "       ru.nickname AS reporterName, b.name AS boardName, hu.nickname AS handlerName "
            + "FROM tb_report r "
            + "JOIN tb_user ru ON ru.id = r.reporter_id "
            + "JOIN tb_board b ON b.id = r.board_id "
            + "LEFT JOIN tb_user hu ON hu.id = r.handler_id "
            + "WHERE r.board_id = #{boardId} AND r.is_deleted = 0 "
            + "<if test='status != null'> AND r.status = #{status} </if>"
            + "ORDER BY r.status ASC, r.id DESC LIMIT #{offset}, #{size}"
            + "</script>")
    List<ReportVO> selectBoardPage(@Param("boardId") Long boardId,
                                   @Param("status") Integer status,
                                   @Param("offset") int offset,
                                   @Param("size") int size);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_report WHERE board_id = #{boardId} AND is_deleted = 0 "
            + "<if test='status != null'> AND status = #{status} </if>"
            + "</script>")
    long countBoardPage(@Param("boardId") Long boardId, @Param("status") Integer status);

    // ---------------- 管理员视角（UC74） ----------------

    @Select("<script>"
            + "SELECT r.id, r.target_type, r.target_id, r.reason, r.status, r.handle_remark, r.create_time, "
            + "       ru.nickname AS reporterName, b.name AS boardName, hu.nickname AS handlerName "
            + "FROM tb_report r "
            + "JOIN tb_user ru ON ru.id = r.reporter_id "
            + "JOIN tb_board b ON b.id = r.board_id "
            + "LEFT JOIN tb_user hu ON hu.id = r.handler_id "
            + "WHERE r.is_deleted = 0 "
            + "<if test='status != null'> AND r.status = #{status} </if>"
            + "ORDER BY r.status ASC, r.id DESC LIMIT #{offset}, #{size}"
            + "</script>")
    List<ReportVO> selectAdminPage(@Param("status") Integer status,
                                   @Param("offset") int offset,
                                   @Param("size") int size);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_report WHERE is_deleted = 0 "
            + "<if test='status != null'> AND status = #{status} </if>"
            + "</script>")
    long countAdminPage(@Param("status") Integer status);

    /**
     * 处理举报（UC48 / UC75 / UC76）。
     *
     * <p>{@code WHERE status = 0} 保证"已被他人处理"时影响行数为 0，
     * 调用方据此抛 {@code REPORT_ALREADY_HANDLED}，避免重复处理。
     */
    @Update("UPDATE tb_report SET status = #{status}, handler_id = #{handlerId}, handle_time = NOW(), "
            + "handle_remark = #{remark} WHERE id = #{id} AND status = 0 AND is_deleted = 0")
    int markHandled(@Param("id") Long id,
                    @Param("status") int status,
                    @Param("handlerId") Long handlerId,
                    @Param("remark") String remark);

    @Select("SELECT COUNT(*) FROM tb_report WHERE status = 0 AND is_deleted = 0")
    int countPending();
}
