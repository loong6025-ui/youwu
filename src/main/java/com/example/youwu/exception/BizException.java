package com.example.youwu.exception;

import com.example.youwu.common.ErrorCode;
import lombok.Getter;

/**
 * 业务异常。
 *
 * 约定：Service 层遇到业务规则不满足时抛这个，由 GlobalExceptionHandler 统一转成响应体。
 * 不要把业务错误一路 try/catch 回 Controller —— 那样每个方法都要写一遍，且容易漏。
 */
@Getter
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    // ---- 常用快捷构造 ----

    public static BizException badRequest(String message) {
        return new BizException(ErrorCode.BAD_REQUEST, message);
    }

    public static BizException notFound(String message) {
        return new BizException(ErrorCode.NOT_FOUND, message);
    }

    public static BizException conflict(String message) {
        return new BizException(ErrorCode.CONFLICT, message);
    }

    public static BizException forbidden(String message) {
        return new BizException(ErrorCode.FORBIDDEN, message);
    }
}
