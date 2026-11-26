package com.tieba.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;

import java.util.stream.Collectors;

/**
 * 全局异常处理（技术项 T02）。
 *
 * <p><b>设计要点：</b>返回真实的 HTTP 语义状态码（不搞"一律 200 再在 body 里放错误"），
 * 前端只需在 Axios 拦截器统一处理 401 即可实现"token 过期自动跳登录"。
 *
 * <p>见 docs/03-接口规范与接口清单.md 1.2 / 1.4 节。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：HTTP 状态码与业务码都来自 ErrorCode */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Void>> handleBizException(BizException e) {
        log.warn("业务异常 code={} msg={}", e.getCode(), e.getMessage());
        return ResponseEntity.status(e.getHttpStatus())
                .body(Result.fail(e.getCode(), e.getMessage()));
    }

    /** @Valid 校验失败（请求体） */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> handleValidException(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("；"));
        return badRequest(msg.isEmpty() ? ErrorCode.PARAM_INVALID.getMessage() : msg);
    }

    /** 表单/查询参数绑定校验失败 */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<Result<Void>> handleBindException(BindException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("；"));
        return badRequest(msg.isEmpty() ? ErrorCode.PARAM_INVALID.getMessage() : msg);
    }

    /** 方法参数上的约束校验失败（@RequestParam / @PathVariable） */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Result<Void>> handleConstraintViolation(ConstraintViolationException e) {
        String msg = e.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.joining("；"));
        return badRequest(msg.isEmpty() ? ErrorCode.PARAM_INVALID.getMessage() : msg);
    }

    /** 缺少必填请求参数 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Result<Void>> handleMissingParam(MissingServletRequestParameterException e) {
        return badRequest("缺少必填参数：" + e.getParameterName());
    }

    /** 参数类型不匹配（例如把 "abc" 传给 Long） */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Result<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return badRequest("参数类型不正确：" + e.getName());
    }

    /** 请求体无法解析（JSON 格式错误） */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<Void>> handleNotReadable(HttpMessageNotReadableException e) {
        return badRequest("请求体格式不正确");
    }

    /**
     * 上传文件超过大小上限。
     *
     * <p><b>为什么单独处理（前后端联调修正）：</b>前端虽然会先检查 5MB，但后端必须再校验一次。
     * 之前超限的请求由 Tomcat 直接重置连接，调用方只看到"连接被断开"（curl 报 000），
     * 拿不到任何可读的错误信息。现在明确返回 413，并给出具体上限。
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Result<Void>> handleMaxUploadSize(MaxUploadSizeExceededException e) {
        log.warn("上传文件超过大小上限：{}", e.getMessage());
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(Result.fail(ErrorCode.PARAM_INVALID.getCode(), "图片不能超过 5 MB，请压缩后重试"));
    }

    /** 请求方法不支持 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(Result.fail(ErrorCode.PARAM_INVALID.getCode(), "不支持的请求方法：" + e.getMethod()));
    }

    /** 404（需要配置 spring.mvc.throw-exception-if-no-handler-found=true 才会触发） */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<Result<Void>> handleNoHandler(NoHandlerFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Result.fail(ErrorCode.NOT_FOUND));
    }

    /**
     * 404：请求了不存在的接口或静态资源。
     *
     * <p><b>为什么单独处理（前后端联调修正）：</b>Spring Boot 3.2 起，访问未映射的路径会抛
     * {@link NoResourceFoundException}，而不是 {@code NoHandlerFoundException}。
     * 之前它落进了下面的兜底 {@code Exception} 分支，于是调用一个**不存在的接口会返回 HTTP 500 +
     * "服务异常"**——前端会以为后端崩了，而不是"这个接口没有"。
     * 现在如实返回 404 + 10404，联调时一眼就能看出是路径写错还是服务挂了。
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> handleNoResource(NoResourceFoundException e) {
        log.warn("请求了不存在的资源：{}", e.getResourcePath());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Result.fail(ErrorCode.NOT_FOUND));
    }

    /**
     * 数据库唯一键冲突兜底。
     *
     * <p>本项目大量依赖唯一键做并发保护（签到、点赞、关注），业务层会主动捕获并转成
     * ALREADY_SIGNED_IN 之类的具体错误；若漏捕获，这里兜底为 409，避免暴露 500 与 SQL 细节。
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Result<Void>> handleDuplicateKey(DuplicateKeyException e) {
        log.warn("唯一键冲突：{}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Result.fail(ErrorCode.PARAM_INVALID.getCode(), "数据已存在，请勿重复操作"));
    }

    /** 其他未预期异常：记录完整堆栈，对外只给统一提示，不泄漏内部细节 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleException(Exception e) {
        log.error("系统异常", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Result.fail(ErrorCode.SYSTEM_ERROR));
    }

    private ResponseEntity<Result<Void>> badRequest(String msg) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Result.fail(ErrorCode.PARAM_INVALID.getCode(), msg));
    }
}
