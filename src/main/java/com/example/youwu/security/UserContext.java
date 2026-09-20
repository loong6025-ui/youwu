package com.example.youwu.security;

import com.example.youwu.common.ErrorCode;
import com.example.youwu.exception.BizException;

/**
 * 当前登录用户的线程上下文。
 *
 * ★ 安全要点（最容易漏、后果最严重的一条）：
 *   Tomcat 复用线程，ThreadLocal 用完必须 clear()。
 *   否则 A 的请求结束后线程被 B 复用，B 会读到 A 的 userId —— 这是彻底的越权。
 *   清理动作放在 JwtInterceptor.afterCompletion 的 finally 语义里执行。
 *
 * ★ 另一条纪律：物灵（AI）的工具方法一律从这里取 userId，
 *   绝不接受大模型传入的 userId 参数。即使模型被提示注入攻击，也无法越权。
 */
public final class UserContext {

    private static final ThreadLocal<Long> CURRENT_USER_ID = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(Long userId) {
        CURRENT_USER_ID.set(userId);
    }

    /** 可能为 null —— 用于公开接口的可选登录场景 */
    public static Long get() {
        return CURRENT_USER_ID.get();
    }

    /** 必须已登录，否则抛 401。需要身份的业务一律用这个 */
    public static Long require() {
        Long userId = CURRENT_USER_ID.get();
        if (userId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return userId;
    }

    public static void clear() {
        CURRENT_USER_ID.remove();
    }
}
