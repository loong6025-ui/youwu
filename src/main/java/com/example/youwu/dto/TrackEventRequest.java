package com.example.youwu.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 单条埋点事件。
 *
 * eventType 必须在前端/后端白名单内；userId 绝不从这里传，
 * 由 JwtInterceptor 解析 token 后写入 UserContext。
 */
@Data
public class TrackEventRequest {

    @NotBlank(message = "eventType 不能为空")
    @Size(max = 64, message = "eventType 过长")
    private String eventType;

    /** ISO 本地时间，例如 2026-12-03T18:56:00.123；为空则用服务端时间 */
    @Size(max = 32, message = "occurredAt 过长")
    private String occurredAt;

    @Size(max = 64, message = "sessionId 过长")
    private String sessionId;

    @Size(max = 32, message = "entityType 过长")
    private String entityType;

    private Long entityId;

    private BigDecimal amount;

    private Map<String, Object> props;

    @Size(max = 64, message = "traceId 过长")
    private String traceId;
}
