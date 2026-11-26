package com.tieba.annotation;

import java.lang.annotation.*;

/**
 * 记录操作日志（技术项 T11）。
 *
 * <p>由 {@code LogAspect} 切面拦截，写入 {@code tb_operation_log}。
 * 适用用例：UC45、UC48、UC55、UC57、UC65、UC69、UC70、UC71、UC73、UC75、UC76、UC78、UC79、UC80
 * （即所有写操作的管理员/吧主用例；UC81 是读日志，不写日志）。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Log {

    /** 业务模块，例如"用户管理""帖子管理" */
    String module() default "";

    /** 操作描述，例如"封禁用户" */
    String operation() default "";

    /** 是否记录请求参数（涉及密码等敏感入参时设为 false） */
    boolean saveParam() default true;
}
