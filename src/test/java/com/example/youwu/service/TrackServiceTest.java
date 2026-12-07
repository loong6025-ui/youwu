package com.example.youwu.service;

import com.example.youwu.common.ErrorCode;
import com.example.youwu.data.KafkaTopics;
import com.example.youwu.data.event.EventEnvelope;
import com.example.youwu.data.event.EventPublisher;
import com.example.youwu.dto.TrackEventRequest;
import com.example.youwu.exception.BizException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TrackServiceTest {

    private EventPublisher eventPublisher;
    private TrackService trackService;

    @BeforeEach
    void setUp() {
        eventPublisher = mock(EventPublisher.class);
        trackService = new TrackService(eventPublisher);
    }

    @Test
    @DisplayName("合法埋点写入 Kafka，敏感 prop 被过滤")
    void 合法埋点写入Kafka() {
        TrackEventRequest request = request("feed_click");
        request.setProps(Map.of("postId", 123, "phone", "13812345678"));

        int accepted = trackService.track(42L, List.of(request));

        assertThat(accepted).isEqualTo(1);
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(eventPublisher).publish(eq(KafkaTopics.EVENTS), eq("42"), payload.capture());

        EventEnvelope event = EventEnvelope.fromJson(payload.getValue());
        assertThat(event.eventType()).isEqualTo("feed_click");
        assertThat(event.userId()).isEqualTo(42L);
        assertThat(event.props()).containsKey("postId");
        assertThat(event.props()).doesNotContainKey("phone");
    }

    @Test
    @DisplayName("关键事件不能冒充埋点")
    void 非法事件类型被拒() {
        assertThatThrownBy(() -> trackService.track(42L, List.of(request("order_paid"))))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getErrorCode())
                        .isEqualTo(ErrorCode.BAD_REQUEST));
    }

    @Test
    @DisplayName("Kafka 挂掉时埋点可丢，不抛给用户")
    void Kafka失败时埋点可丢() {
        doThrow(new IllegalStateException("kafka down"))
                .when(eventPublisher).publish(anyString(), anyString(), anyString());

        int accepted = trackService.track(42L, List.of(request("feed_impression")));

        assertThat(accepted).isZero();
    }

    @Test
    @DisplayName("匿名埋点 userId=0，Kafka key 为 0")
    void 匿名事件userId为0() {
        int accepted = trackService.track(null, List.of(request("app_open")));

        assertThat(accepted).isEqualTo(1);
        verify(eventPublisher).publish(eq(KafkaTopics.EVENTS), eq("0"), anyString());
    }

    private TrackEventRequest request(String eventType) {
        TrackEventRequest request = new TrackEventRequest();
        request.setEventType(eventType);
        request.setSessionId("s1");
        request.setOccurredAt("2026-12-03T18:00:00");
        return request;
    }
}
