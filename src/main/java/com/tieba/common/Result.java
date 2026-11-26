package com.tieba.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 统一响应体（技术项 T01）。
 *
 * <p>结构与 docs/03-接口规范与接口清单.md 1.3 节完全一致：
 * <pre>{ "code": 0, "msg": "success", "data": {...}, "timestamp": 1790000000000 }</pre>
 *
 * <p><b>约定：</b>{@code code = 0} 表示成功；非 0 为业务错误码（见 {@link ErrorCode}）。
 * HTTP 状态码使用真实语义码，由 {@link GlobalExceptionHandler} 设置，不是一律 200。
 *
 * @param <T> 业务数据类型
 */
@Data
@Schema(description = "统一响应体")
public class Result<T> implements Serializable {

    @Schema(description = "业务码，0 表示成功", example = "0")
    private int code;

    @Schema(description = "提示信息", example = "success")
    private String msg;

    @Schema(description = "业务数据，无数据时为 null")
    private T data;

    @Schema(description = "服务端毫秒时间戳", example = "1790000000000")
    private long timestamp;

    public Result() {
        this.timestamp = System.currentTimeMillis();
    }

    public Result(int code, String msg, T data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
        this.timestamp = System.currentTimeMillis();
    }

    public static <T> Result<T> ok(T data) {
        return new Result<>(ErrorCode.SUCCESS.getCode(), ErrorCode.SUCCESS.getMessage(), data);
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> fail(int code, String msg) {
        return new Result<>(code, msg, null);
    }

    public static <T> Result<T> fail(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getMessage(), null);
    }

    public static <T> Result<T> fail(ErrorCode errorCode, String msg) {
        return new Result<>(errorCode.getCode(), msg, null);
    }
}
