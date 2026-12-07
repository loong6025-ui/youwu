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
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * JWT 鉴权拦截器。
 *
 * 相对原实现的改动：原代码在每个 Controller 方法里手工解析
 * {@code @RequestHeader("token")}，任意一个新增接口漏写就是越权漏洞。
 * 现在统一在入口拦截，业务代码只从 {@link UserContext} 取用户。
 *
 * ★ 为什么规则是"方法 + 路径"而不是只有路径：
 *   {@code GET /api/posts/123}（看帖子）应当公开，
 *   {@code POST /api/posts}（发布）必须登录，
 *   但两者路径前缀相同，仅凭路径无法区分。
 *   如果只用 excludePathPatterns 放行 /api/posts/**，发布接口会一起裸奔。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final PathPatternParser PATTERN_PARSER = PathPatternParser.defaultInstance;

    /** 公开访问规则。未在此列表中的 /api/** 一律要求有效令牌 */
    private static final List<PublicRule> PUBLIC_RULES = List.of(
            new PublicRule(HttpMethod.POST, "/api/user/register"),
            new PublicRule(HttpMethod.POST, "/api/user/login"),
            new PublicRule(HttpMethod.POST, "/api/track"),
            new PublicRule(HttpMethod.GET, "/api/feed"),
            new PublicRule(HttpMethod.GET, "/api/posts/*"),
            new PublicRule(HttpMethod.GET, "/api/posts/*/comments"),
            new PublicRule(HttpMethod.GET, "/api/users/*"),
            new PublicRule(HttpMethod.GET, "/api/users/*/posts"),
            new PublicRule(HttpMethod.GET, "/api/items/*")
    );

    private final JwtUtil jwtUtil;

    private record PublicRule(HttpMethod method, PathPattern pattern) {
        PublicRule(HttpMethod method, String pattern) {
            this(method, PATTERN_PARSER.parse(pattern));
        }
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // CORS 预检不带 Authorization，必须放行
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }

        boolean isPublic = isPublic(request);

        // 公开路径：有令牌就解析（便于展示"我已点赞"这类个性化信息），
        // 令牌无效也不拦 —— 否则 token 过期的用户连首页都刷不了
        if (isPublic) {
            String token = extractToken(request);
            if (token != null) {
                try {
                    UserContext.set(jwtUtil.parseUserId(token));
                } catch (JwtException | IllegalArgumentException e) {
                    log.debug("公开路径上的无效令牌，按匿名处理: {}", e.getMessage());
                    UserContext.clear();
                }
            }
            return true;
        }

        String token = extractToken(request);
        if (token == null) {
            writeUnauthorized(response);
            return false;
        }
        try {
            UserContext.set(jwtUtil.parseUserId(token));
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            // 不区分"过期"与"签名错误"—— 那会告诉攻击者他的伪造走对了哪一步
            log.debug("token 校验失败: {}", e.getMessage());
            writeUnauthorized(response);
            return false;
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // ★ 必须清理。Tomcat 复用线程，残留的 userId 会让下一个请求读到别人的身份，
        //   这是彻底的横向越权。
        UserContext.clear();
    }

    private boolean isPublic(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        PathContainer container = PathContainer.parsePath(path);
        return PUBLIC_RULES.stream()
                .anyMatch(rule -> rule.method().matches(method) && rule.pattern().matches(container));
    }

    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return null;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }

    private void writeUnauthorized(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_OK); // 业务码在响应体里，与全局约定一致
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        try {
            response.getWriter().write(
                    "{\"code\":" + ErrorCode.UNAUTHORIZED.getCode()
                            + ",\"message\":\"" + ErrorCode.UNAUTHORIZED.getMessage() + "\",\"data\":null}");
        } catch (Exception e) {
            log.error("写鉴权失败响应时出错", e);
        }
    }
}
