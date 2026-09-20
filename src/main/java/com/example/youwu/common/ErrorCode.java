package com.example.youwu.common;

import lombok.Getter;

/**
 * 统一错误码。
 *
 * 为什么需要它：原实现里"用户名已存在"这类业务错误也返回 500，
 * 前端无法区分"服务挂了"和"你参数填错了"，也无法据此做不同的 UI 反馈。
 */
@Getter
public enum ErrorCode {

    SUCCESS(200, "success"),

    BAD_REQUEST(400, "参数错误"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "无权限执行该操作"),
    NOT_FOUND(404, "资源不存在"),
    /** 用于重复下单、商品已被买走等状态冲突场景 */
    CONFLICT(409, "状态冲突"),
    TOO_MANY_REQUESTS(429, "请求过于频繁，请稍后再试"),

    INTERNAL_ERROR(500, "服务器内部错误");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
