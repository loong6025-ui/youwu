package com.example.youwu.common;

import lombok.Getter;

/**
 * 统一响应体。
 *
 * 注意 code 的语义已修正：业务错误不再一律返回 500，
 * 而是按 {@link ErrorCode} 返回 400/401/403/404/409 等，前端可据此区分处理。
 */
@Getter
public class Result<T> {

    private final Integer code;
    private final String message;
    private final T data;

    private Result(Integer code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> Result<T> success(T data) {
        return new Result<>(ErrorCode.SUCCESS.getCode(), ErrorCode.SUCCESS.getMessage(), data);
    }

    public static Result<Void> success() {
        return new Result<>(ErrorCode.SUCCESS.getCode(), ErrorCode.SUCCESS.getMessage(), null);
    }

    public static <T> Result<T> error(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getMessage(), null);
    }

    public static <T> Result<T> error(ErrorCode errorCode, String message) {
        return new Result<>(errorCode.getCode(), message, null);
    }

    /**
     * 仅用于确实无法归类的意外错误。
     * 业务逻辑请使用 {@link #error(ErrorCode)}，不要用这个。
     */
    public static <T> Result<T> error(String message) {
        return new Result<>(ErrorCode.INTERNAL_ERROR.getCode(), message, null);
    }
}
