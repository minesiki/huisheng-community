package com.tieba.mapper;

import com.tieba.dto.vo.UserAdminVO;
import com.tieba.entity.User;
import org.apache.ibatis.annotations.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户表 Mapper（docs/01 第 4.1 / 5.1 节）。
 *
 * <p>约定：本表用<b>逻辑删除</b>，因此所有查询都带 {@code is_deleted = 0}。
 */
@Mapper
public interface UserMapper {

    @Select("SELECT * FROM tb_user WHERE id = #{id} AND is_deleted = 0")
    User selectById(@Param("id") Long id);

    @Select("SELECT * FROM tb_user WHERE username = #{username} AND is_deleted = 0")
    User selectByUsername(@Param("username") String username);

    /** 按昵称精确匹配，供回复中的 @提及 解析使用（UC28）；昵称可重复，取最早注册的一个 */
    @Select("SELECT * FROM tb_user WHERE nickname = #{nickname} AND is_deleted = 0 ORDER BY id ASC LIMIT 1")
    User selectByNickname(@Param("nickname") String nickname);

    /** 邮箱唯一性校验：只校验非空邮箱；MySQL 唯一索引允许多行 NULL，故不填邮箱不会冲突 */
    @Select("SELECT * FROM tb_user WHERE email = #{email} AND is_deleted = 0 LIMIT 1")
    User selectByEmail(@Param("email") String email);

    @Insert("INSERT INTO tb_user (username, password, nickname, email, avatar, gender, signature, role, status, "
            + "experience, user_level) "
            + "VALUES (#{username}, #{password}, #{nickname}, #{email}, #{avatar}, #{gender}, #{signature}, "
            + "#{role}, #{status}, #{experience}, #{userLevel})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    @Update("UPDATE tb_user SET nickname = #{nickname}, gender = #{gender}, birthday = #{birthday}, "
            + "signature = #{signature} WHERE id = #{id} AND is_deleted = 0")
    int updateProfile(User user);

    @Update("UPDATE tb_user SET password = #{password} WHERE id = #{id} AND is_deleted = 0")
    int updatePassword(@Param("id") Long id, @Param("password") String password);

    /** 更换头像（UC11） */
    @Update("UPDATE tb_user SET avatar = #{avatar} WHERE id = #{id} AND is_deleted = 0")
    int updateAvatar(User user);

    @Update("UPDATE tb_user SET status = #{status} WHERE id = #{id} AND is_deleted = 0")
    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    @Update("UPDATE tb_user SET role = #{role} WHERE id = #{id} AND is_deleted = 0")
    int updateRole(@Param("id") Long id, @Param("role") String role);

    /** 经验值递增：用 SET x = x + n 让数据库自己算，避免读改写竞态 */
    @Update("UPDATE tb_user SET experience = experience + #{delta} WHERE id = #{id} AND is_deleted = 0")
    int addExperience(@Param("id") Long id, @Param("delta") int delta);

    @Update("UPDATE tb_user SET user_level = #{level} WHERE id = #{id} AND is_deleted = 0")
    int updateLevel(@Param("id") Long id, @Param("level") int level);

    @Update("UPDATE tb_user SET last_sign_date = #{date} WHERE id = #{id} AND is_deleted = 0")
    int updateLastSignDate(@Param("id") Long id, @Param("date") LocalDate date);

    @Update("UPDATE tb_user SET is_deleted = 1 WHERE id = #{id} AND is_deleted = 0")
    int logicalDelete(@Param("id") Long id);

    /** 管理员编辑用户（UC53）：昵称/邮箱/角色/状态 */
    @Update("UPDATE tb_user SET nickname = #{nickname}, email = #{email}, role = #{role}, status = #{status} "
            + "WHERE id = #{id} AND is_deleted = 0")
    int updateByAdmin(User user);

    // ---------------- 后台分页与搜索（UC50 / UC51） ----------------

    @Select("<script>"
            + "SELECT id, username, nickname, email, role, status, experience, create_time "
            + "FROM tb_user WHERE is_deleted = 0 "
            + "<if test='keyword != null and keyword != \"\"'>"
            + "  AND (username LIKE CONCAT('%', #{keyword}, '%') OR nickname LIKE CONCAT('%', #{keyword}, '%')) "
            + "</if>"
            + "ORDER BY id DESC LIMIT #{offset}, #{size}"
            + "</script>")
    List<UserAdminVO> selectAdminPage(@Param("keyword") String keyword,
                                      @Param("offset") int offset,
                                      @Param("size") int size);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_user WHERE is_deleted = 0 "
            + "<if test='keyword != null and keyword != \"\"'>"
            + "  AND (username LIKE CONCAT('%', #{keyword}, '%') OR nickname LIKE CONCAT('%', #{keyword}, '%')) "
            + "</if>"
            + "</script>")
    long countAdmin(@Param("keyword") String keyword);

    // ---------------- 统计（UC82 / 定时任务 T13） ----------------

    @Select("SELECT COUNT(*) FROM tb_user WHERE is_deleted = 0")
    int countAll();

    @Select("SELECT COUNT(*) FROM tb_user WHERE is_deleted = 0 AND create_time >= #{since}")
    int countNewSince(@Param("since") LocalDateTime since);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_user WHERE username = #{username} AND is_deleted = 0 "
            + "<if test='excludeId != null'> AND id != #{excludeId} </if>"
            + "</script>")
    int countByUsername(@Param("username") String username, @Param("excludeId") Long excludeId);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tb_user WHERE email = #{email} AND is_deleted = 0 "
            + "<if test='excludeId != null'> AND id != #{excludeId} </if>"
            + "</script>")
    int countByEmail(@Param("email") String email, @Param("excludeId") Long excludeId);

    /** 用户主页的发帖数（UC09） */
    @Select("SELECT COUNT(*) FROM tb_post WHERE user_id = #{userId} AND is_deleted = 0")
    int countUserPosts(@Param("userId") Long userId);
}
