package com.example.youwu.config;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * JWT 配置。
 *
 * 为什么要有 @PostConstruct 的长度校验：
 * HS256 要求密钥至少 256 位（32 字节）。如果配了个短密钥，
 * jjwt 会在首次签发 token 时才抛异常 —— 那是运行期、在用户请求路径上。
 * 提前到启动时校验，问题暴露得更早、更清楚。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    /** 签名密钥。来自环境变量 JWT_SECRET，绝不硬编码在源码里 */
    private String secret;

    /** token 有效期（小时） */
    private long expireHours = 24;

    @PostConstruct
    void validate() {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT_SECRET 未配置。请设置环境变量 JWT_SECRET，"
                            + "或复制 application-local.yaml.example 为 application-local.yaml 并填写。");
        }
        int bytes = secret.getBytes(StandardCharsets.UTF_8).length;
        if (bytes < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET 长度不足：" + bytes + " 字节，HS256 要求至少 32 字节。"
                            + "生成方式：openssl rand -base64 48");
        }
        if (expireHours <= 0) {
            throw new IllegalStateException("app.jwt.expire-hours 必须为正数");
        }
    }

    public long getExpireMillis() {
        return expireHours * 60 * 60 * 1000;
    }
}
