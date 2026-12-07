package com.example.youwu.service;

import com.example.youwu.data.KafkaTopics;
import com.example.youwu.data.event.EventEnvelope;
import com.example.youwu.data.event.EventPublisher;
import com.example.youwu.dto.TrackEventRequest;
import com.example.youwu.exception.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 埋点服务。
 *
 * 只接“可丢”的遥测事件：曝光、点击、浏览、AI 对话埋点。
 * 发帖/下单/支付等关键事件不从这里走，走后端 Outbox。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TrackService {

    private static final Set<String> ALLOWED_EVENT_TYPES = Set.of(
            "app_open",
            "feed_impression",
            "feed_click",
            "post_detail_view",
            "post_publish_clicked",
            "ai_chat_started",
            "ai_chat_finished"
    );

    private static final Set<String> SENSITIVE_PROP_KEY_PARTS = Set.of(
            "phone", "email", "password", "token", "secret", "idcard", "national_id", "address"
    );

    private static final int MAX_PROPS_JSON_LENGTH = 4096;

    private final EventPublisher eventPublisher;

    /**
     * @return 成功投递到 Kafka 的事件数
     */
    public int track(Long userId, List<TrackEventRequest> events) {
        int accepted = 0;
        for (TrackEventRequest request : events) {
            if (!ALLOWED_EVENT_TYPES.contains(request.getEventType())) {
                throw BizException.badRequest("不支持的 eventType: " + request.getEventType());
            }

            Map<String, Object> props = sanitizeProps(request.getProps());
            if (EventEnvelope.propsToJson(props).length() > MAX_PROPS_JSON_LENGTH) {
                throw BizException.badRequest("props 过大");
            }

            EventEnvelope envelope = EventEnvelope.create(
                    request.getEventType(),
                    userId,
                    request.getSessionId(),
                    request.getEntityType(),
                    request.getEntityId(),
                    request.getOccurredAt(),
                    request.getAmount(),
                    props,
                    request.getTraceId()
            );

            try {
                eventPublisher.publish(KafkaTopics.EVENTS,
                        String.valueOf(userId == null ? 0L : userId),
                        envelope.toJson());
                accepted++;
            } catch (Exception e) {
                // 埋点可丢：单条失败不影响整批，也不阻塞用户请求
                log.warn("埋点发送失败 eventType={} userId={}", request.getEventType(), userId, e);
            }
        }
        return accepted;
    }

    private Map<String, Object> sanitizeProps(Map<String, Object> props) {
        if (props == null || props.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> clean = new HashMap<>();
        for (Map.Entry<String, Object> entry : props.entrySet()) {
            String key = entry.getKey();
            if (key == null) {
                continue;
            }
            String lower = key.toLowerCase(Locale.ROOT);
            if (SENSITIVE_PROP_KEY_PARTS.stream().anyMatch(lower::contains)) {
                continue;
            }
            Object value = entry.getValue();
            if (value instanceof String s && s.length() > 200) {
                value = s.substring(0, 200);
            }
            clean.put(key, value);
        }
        return clean;
    }
}
