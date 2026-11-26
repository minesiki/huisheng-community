package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 操作日志表 tb_operation_log（docs/01 第 4.14 节）。由 AOP 切面写入，只增不改不删。 */
@Data
public class OperationLog {

    private Long id;
    private Long adminId;
    /** 操作人用户名（冗余，便于查询） */
    private String adminName;
    private String module;
    private String operation;
    private String requestUrl;
    private String httpMethod;
    private String requestParam;
    private String ip;
    private Integer costTime;
    /** 1成功 0失败 */
    private Integer isSuccess;
    private String errorMsg;
    private LocalDateTime createTime;
}
