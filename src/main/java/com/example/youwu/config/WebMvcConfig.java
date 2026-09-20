package com.example.youwu.config;

import com.example.youwu.security.JwtInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 层配置：注册鉴权拦截器。
 *
 * 拦截器覆盖全部 /api/**，公开规则由 {@link JwtInterceptor} 内部按
 * "HTTP 方法 + 路径"判断，而不是在这里用 excludePathPatterns。
 * 原因见 JwtInterceptor 的类注释：仅凭路径无法区分
 * GET /api/posts/{id}（公开）与 POST /api/posts（需登录）。
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**");
    }
}
