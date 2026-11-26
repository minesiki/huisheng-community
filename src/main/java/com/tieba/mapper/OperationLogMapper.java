package com.tieba.mapper;

import com.tieba.dto.vo.OperationLogVO;
import com.tieba.entity.OperationLog;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 操作日志表 Mapper（docs/01 第 4.14 节）。
 *
 * <p>由 AOP 切面（技术项 T11）自动写入，<b>只增不改不删</b>，因此没有 is_deleted。
 */
@Mapper
public interface OperationLogMapper {

    @Insert("INSERT INTO tb_operation_log (admin_id, admin_name, module, operation, request_url, http_method, "
            + "request_param, ip, cost_time, is_success, error_msg) "
            + "VALUES (#{adminId}, #{adminName}, #{module}, #{operation}, #{requestUrl}, #{httpMethod}, "
            + "#{requestParam}, #{ip}, #{costTime}, #{isSuccess}, #{errorMsg})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(OperationLog log);

    @Select("<script>"
            + "SELECT id, admin_name, module, operation, request_url, http_method, ip, cost_time, "
            + "       is_success, create_time "
            + "FROM tb_operation_log WHERE 1 = 1 "
            + "<if test='adminId != null'> AND admin_id = #{adminId} </if>"
            + "<if test='module != null and module != \"\"'> AND module LIKE CONCAT('%', #{module}, '%') </if>"
            + "ORDER BY id DESC LIMIT #{offset}, #{size}"
            + "</script>")
    List<OperationLogVO> selectPage(@Param("adminId") Long adminId,
                                    @Param("module") String module,
                                    @Param("offset") int offset,
                                    @Param("size") int size);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_operation_log WHERE 1 = 1 "
            + "<if test='adminId != null'> AND admin_id = #{adminId} </if>"
            + "<if test='module != null and module != \"\"'> AND module LIKE CONCAT('%', #{module}, '%') </if>"
            + "</script>")
    long countPage(@Param("adminId") Long adminId, @Param("module") String module);
}
