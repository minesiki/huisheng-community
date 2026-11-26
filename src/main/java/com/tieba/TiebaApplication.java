package com.tieba;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * 仿贴吧系统 · 后端启动类。
 *
 * <p>技术栈：Spring Boot 4.0.8 + MyBatis 4.0.1 + springdoc 3.0.3 + JDK 21 + MySQL 9.7.2 + Redis。
 *
 * <p>启动后：
 * <ul>
 *   <li>业务接口前缀 {@code /api/v1}</li>
 *   <li>Swagger UI：<a href="http://localhost:8081/swagger-ui.html">http://localhost:8081/swagger-ui.html</a></li>
 *   <li>WebSocket：{@code ws://localhost:8081/ws?token=<JWT>}</li>
 * </ul>
 */
@SpringBootApplication
@MapperScan("com.tieba.mapper")
@EnableTransactionManagement
@EnableScheduling   // 定时任务：浏览量回写、每日统计（技术项 T13）
public class TiebaApplication {

    public static void main(String[] args) {
        SpringApplication.run(TiebaApplication.class, args);
    }
}
