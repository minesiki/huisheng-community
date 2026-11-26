package com.tieba.common;

import lombok.Getter;

/**
 * 业务异常。
 *
 * <p><b>为什么继承 {@link RuntimeException}：</b>Spring 的 {@code @Transactional} 默认只对运行时异常回滚。
 * 若继承受检异常，事务不会回滚，会出现「发帖成功但计数没加」这类脏数据（见 docs/01 第 6.1 节）。
 *
 * <p>抛出方式统一为：{@code throw ErrorCode.XXX.toException();}
 */
@Getter
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public int getCode() {
        return errorCode.getCode();
    }

    public int getHttpStatus() {
        return errorCode.getHttpStatus();
    }
}
