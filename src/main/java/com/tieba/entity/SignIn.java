package com.tieba.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 签到记录表 tb_sign_in（docs/01 第 4.15 节）。唯一键 uk_user_date 天然防止重复签到。 */
@Data
public class SignIn {

    private Long id;
    private Long userId;
    private LocalDate signDate;
    private Integer experience;
    private LocalDateTime createTime;
}
