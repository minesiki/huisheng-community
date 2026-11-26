package com.tieba.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档配置（技术项 T14）。
 *
 * <p>访问地址：<a href="http://localhost:8081/swagger-ui.html">/swagger-ui.html</a>
 *
 * <p>注意：本项目用 <b>springdoc-openapi 3.0.3</b>（对应 Spring Boot 4.0.x 线）。
 * Knife4j 目前没有核实到适配 Boot 4 的版本，不要替换（见 docs/01 第 8 节）。
 */
@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI tiebaOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("回声社区 API")
                        .description("""
                                回声社区 · 课程小组作业后端接口文档

                                > **命名约定**：产品名为「回声社区」；界面上把讨论板块称作「兴趣吧」，
                                > 内部表名与接口路径沿用「吧 / board」写法，两者是同一概念（见 00 文档命名约定）。

                                **鉴权方式**：先调 `/api/v1/auth/login` 拿到 token，
                                点右上角 Authorize 填入 token（不需要手写 Bearer 前缀）。

                                **统一响应体**：`{ code, msg, data, timestamp }`，code = 0 表示成功。

                                **分页约定**：`page` 从 1 开始，`size` 默认 10、上限 50。

                                **ID 类型**：所有 ID 均以字符串返回，避免前端大整数精度丢失。
                                """)
                        .version("1.1.0")
                        .contact(new Contact().name("课程小组")))
                .components(new Components().addSecuritySchemes(SECURITY_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("填入登录接口返回的 token 即可")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME));
    }
}
