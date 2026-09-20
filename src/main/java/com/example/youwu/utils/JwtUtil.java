package com.example.youwu.utils;

import com.example.youwu.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 签发与校验。
 *
 * 相对原实现的改动：
 *   1. 密钥不再硬编码在源码里 —— 改为从 {@link JwtProperties} 注入
 *   2. 由静态工具类改为 Spring Bean，因为密钥现在是运行期配置而非编译期常量
 *   3. jjwt 从 0.11.5 升到 0.12.7，API 有变更（builder/parser 的写法）
 *
 * token 载荷只放 userId。不放昵称、手机号等任何 PII ——
 * JWT 的 payload 是 base64 编码而非加密，任何人都能解开看。
 */
@Component
@RequiredArgsConstructor
public class JwtUtil {

    private final JwtProperties jwtProperties;

    private SecretKey signingKey;

    private SecretKey key() {
        if (signingKey == null) {
            signingKey = Keys.hmacShaKeyFor(
                    jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));
        }
        return signingKey;
    }

    public String generateToken(Long userId) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .issuedAt(now)
                .expiration(new Date(now.getTime() + jwtProperties.getExpireMillis()))
                .signWith(key())
                .compact();
    }

    /**
     * 解析并校验 token，返回 userId。
     *
     * @throws JwtException 签名不合法、已过期、格式错误
     */
    public Long parseUserId(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return Long.valueOf(claims.getSubject());
    }
}
