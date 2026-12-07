package com.example.youwu.data.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;

/**
 * 统一事件信封。
 *
 * 埋点、Outbox、Kafka、ClickHouse 都用这一个结构，
 * 避免每接一种事件就重新定义一套字段。
 *
 * 这里显式使用 Jackson 2（com.fasterxml），
 * 与 MyBatis-Plus 的 JacksonTypeHandler 保持一致；
 * 不依赖 Spring MVC 的 Jackson 3 注入，避免版本混淆。
 */
public record EventEnvelope(
        String eventId,
        String eventType,
        Long userId,
        String sessionId,
        String entityType,
        Long entityId,
        String occurredAt,
        BigDecimal amount,
        Map<String, Object> props,
        String traceId
) {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    public static EventEnvelope create(String eventType,
                                       Long userId,
                                       String sessionId,
                                       String entityType,
                                       Long entityId,
                                       String occurredAt,
                                       BigDecimal amount,
                                       Map<String, Object> props,
                                       String traceId) {
        return new EventEnvelope(
                UUID.randomUUID().toString(),
                eventType,
                userId == null ? 0L : userId,
                sessionId == null ? "" : sessionId,
                entityType == null ? "" : entityType,
                entityId == null ? 0L : entityId,
                occurredAt == null || occurredAt.isBlank()
                        ? LocalDateTime.now().format(TIME_FORMAT)
                        : occurredAt,
                amount == null ? BigDecimal.ZERO : amount,
                props == null ? Map.of() : props,
                traceId == null ? "" : traceId
        );
    }

    public String toJson() {
        return toJson(this);
    }

    public static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    public static EventEnvelope fromJson(String json) {
        try {
            return MAPPER.readValue(json, EventEnvelope.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("事件反序列化失败", e);
        }
    }

    public static String propsToJson(Map<String, Object> props) {
        try {
            return MAPPER.writeValueAsString(props == null ? Map.of() : props);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("props 序列化失败", e);
        }
    }
}
