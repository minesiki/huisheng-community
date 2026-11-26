package com.tieba.common;

import lombok.Getter;

/**
 * 业务错误码表（docs/03-接口规范与接口清单.md 1.4 节）。
 *
 * <p>分段规则：{@code 10xxx} 用户类、{@code 400/401/403/404} 语义类、{@code 104xx} 限流、{@code 105xx} 系统。
 * 前端只需按分段处理，不必逐个硬编码。
 *
 * <p><b>约定：</b>Service 层校验失败一律 {@code throw new BizException(ErrorCode.XXX)}，
 * 由 {@link GlobalExceptionHandler} 转成「HTTP 状态码 + 统一响应体」，Service 不返回错误码对象。
 */
@Getter
public enum ErrorCode {

    SUCCESS(0, 200, "success"),

    // ---------- 通用 ----------
    PARAM_INVALID(10001, 400, "参数校验失败"),
    NOT_LOGIN(10100, 401, "未登录或登录已过期"),
    NO_PERMISSION(10101, 403, "无权限操作"),
    USER_BANNED(10102, 403, "账号已被封禁，请联系管理员"),
    NOT_BOARD_OWNER(10103, 403, "不是本吧吧主，无权操作"),
    NOT_FOUND(10200, 404, "资源不存在"),

    // ---------- 用户 ----------
    USERNAME_EXISTS(10300, 409, "该用户名已被注册"),
    EMAIL_EXISTS(10301, 409, "该邮箱已被注册"),
    LOGIN_FAILED(10302, 409, "用户名或密码错误"),
    OLD_PASSWORD_WRONG(10303, 409, "原密码错误"),
    ALREADY_SIGNED_IN(10304, 409, "今天已经签到过了"),

    // ---------- 吧 ----------
    BOARD_NAME_EXISTS(10305, 409, "该吧名已存在"),
    BOARD_APPLY_DUPLICATE(10306, 409, "你已提交过该吧的申请，请耐心等待审核"),
    BOARD_HAS_OWNER(10307, 409, "该吧已有吧主，请先撤销"),
    APPLY_ALREADY_HANDLED(10308, 409, "该申请已被处理"),

    // ---------- 内容 ----------
    SENSITIVE_WORD(10309, 409, "内容包含违规词汇，请修改后重试"),
    POST_TOO_FREQUENT(10310, 409, "发帖过于频繁，请稍后再试"),
    CANNOT_OPERATE_SELF(10311, 409, "不能对自己执行该操作"),
    TOP_LIMIT_EXCEEDED(10312, 409, "置顶帖已达上限，请先取消其他置顶"),
    REPORT_ALREADY_HANDLED(10313, 409, "该举报已被处理"),

    // ---------- 限流 / 系统 ----------
    TOO_MANY_REQUESTS(10400, 429, "请求过于频繁，请稍后再试"),
    SYSTEM_ERROR(10500, 500, "服务异常，请稍后重试");

    /** 业务码，0 表示成功 */
    private final int code;
    /** 对应的 HTTP 状态码 */
    private final int httpStatus;
    /** 默认提示信息 */
    private final String message;

    ErrorCode(int code, int httpStatus, String message) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
    }

    /** 便捷方法：直接抛出对应业务异常 */
    public BizException toException() {
        return new BizException(this);
    }

    /** 便捷方法：抛出自定义提示的业务异常（业务码不变） */
    public BizException toException(String message) {
        return new BizException(this, message);
    }
}
