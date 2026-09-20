package com.example.youwu.config;

import com.example.youwu.security.JwtInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 层配置：注册鉴权拦截器。
 *
 * 白名单思路是【默认拦截，显式放行】——
 * 新增接口默认受保护，忘记配置的后果是"接口不可用"（立刻会被发现），
 * 而不是"接口裸奔"（可能很久都没人发现）。这个失败方向是刻意选的。
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        // 认证入口
                        "/api/user/register",
                        "/api/user/login",
                        // 公开浏览类接口（信息流、帖子详情、商品详情、他人主页）
                        "/api/feed/**",
                        "/api/search/**",
                        // 错误页
                        "/error"
                );
    }
}
