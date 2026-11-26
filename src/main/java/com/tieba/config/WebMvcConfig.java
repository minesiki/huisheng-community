package com.tieba.config;

import com.tieba.interceptor.JwtInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/**
 * Web MVC 配置：注册鉴权拦截器、上传目录静态映射、开发期 CORS。
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;

    @Value("${tieba.upload.dir:./uploads}")
    private String uploadDir;

    @Value("${tieba.upload.url-prefix:/uploads}")
    private String urlPrefix;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 只拦业务接口；Swagger、静态资源不拦
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**");
    }

    /** 上传的图片通过 /uploads/** 直接访问（本地磁盘存储，课程项目不引入 OSS） */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String absolute = Paths.get(uploadDir).toAbsolutePath().normalize().toString();
        registry.addResourceHandler(urlPrefix + "/**")
                .addResourceLocations("file:" + absolute + "/");
    }

    /**
     * 开发期跨域配置。
     *
     * <p>前端 vue 跑在 5173 端口，与后端 8081 不同源，必须放行。
     * 生产环境应改为白名单具体域名（此处用 allowedOriginPatterns 是为了兼容带凭证的场景）。
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
