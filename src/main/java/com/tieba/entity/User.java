package com.tieba.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用户表 tb_user（docs/01-数据库设计.md 4.1 节）。
 *
 * <p>注意：{@code role} 是<b>全局角色</b>（user / admin），永远不会是 owner。
 * 吧主身份存在 {@link BoardMember#getRole()}。
 */
@Data
public class User {

    private Long id;
    private String username;
    /** BCrypt 密文，60 字符 */
    private String password;
    private String nickname;
    private String email;
    private String avatar;
    /** 0未知 1男 2女 */
    private Integer gender;
    private LocalDate birthday;
    private String signature;
    /** 全局角色：user / admin */
    private String role;
    /** 1正常 0封禁 */
    private Integer status;
    private Integer experience;
    /** 等级（故意不叫 level，避免与保留字混淆） */
    private Integer userLevel;
    private LocalDate lastSignDate;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    /** 逻辑删除 0正常 1已删 */
    private Integer isDeleted;
}
