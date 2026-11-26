package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 敏感词表 tb_sensitive_word（docs/01 第 4.13 节）。
 *
 * <p><b>物理删除</b>：本表有 uk_word 唯一键，若用逻辑删除会导致"删掉再加回来"报唯一键冲突。
 */
@Data
public class SensitiveWord {

    private Long id;
    private String word;
    private LocalDateTime createTime;
}
