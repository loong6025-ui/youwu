package com.example.youwu.security;

import com.example.youwu.common.ErrorCode;
import com.example.youwu.utils.JwtUtil;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * JWT 鉴权拦截器。
 *
 * 相对原实现的改动：原代码在每个 Controller 方法里手工解析
 * {@code @RequestHeader("token")}，任意一个新增接口漏写就是越权漏洞。
 * 现在统一在入口拦截，业务代码只从 {@link UserContext} 取用户。
 *
 * 令牌传递方式改为标准的 {@code Authorization: Bearer <token>}。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // CORS 预检请求不带 Authorization，必须放行，否则跨域直接失败
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            writeUnauthorized(response, ErrorCode.UNAUTHORIZED.getMessage());
            return false;
        }

        String token = header.substring(BEARER_PREFIX.length()).trim();
        try {
            Long userId = jwtUtil.parseUserId(token);
            UserContext.set(userId);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            // 不把异常细节返回给客户端 —— 那会告诉攻击者 token 是过期了还是签名错了
            log.debug("token 校验失败: {}", e.getMessage());
            writeUnauthorized(response, ErrorCode.UNAUTHORIZED.getMessage());
            return false;
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // ★ 必须清理，且必须在 afterCompletion 而非 preHandle 的异常分支里做。
        //   线程池复用线程时，残留的 userId 会让下一个请求读到别人的身份。
        UserContext.clear();
    }

    private void writeUnauthorized(HttpServletResponse response, String message) {
        response.setStatus(HttpServletResponse.SC_OK); // 业务码放在响应体里，与全局约定一致
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        try {
            response.getWriter().write(
                    "{\"code\":" + ErrorCode.UNAUTHORIZED.getCode()
                            + ",\"message\":\"" + message + "\",\"data\":null}");
        } catch (Exception e) {
            log.error("写鉴权失败响应时出错", e);
        }
    }
}
