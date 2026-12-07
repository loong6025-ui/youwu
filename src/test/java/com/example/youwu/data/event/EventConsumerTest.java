package com.example.youwu.data.event;

import com.example.youwu.data.ClickHouseClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.kafka.support.Acknowledgment;

import java.time.Duration;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventConsumerTest {

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private ClickHouseClient clickHouseClient;

    @Mock
    private Acknowledgment acknowledgment;

    private EventConsumer consumer;

    @BeforeEach
    void setUp() {
        lenient().when(redis.opsForValue()).thenReturn(valueOperations);
        consumer = new EventConsumer(redis, clickHouseClient);
    }

    @Test
    @DisplayName("首次消费写入 ClickHouse 并 ack")
    void 首次消费写入并ack() {
        when(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(true);

        consumer.onEvent(payload(), acknowledgment);

        verify(clickHouseClient).insertEvent(any(EventEnvelope.class));
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("重复 event_id 直接 ack，不再写 ClickHouse")
    void 重复事件跳过() {
        when(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(false);

        consumer.onEvent(payload(), acknowledgment);

        verify(clickHouseClient, never()).insertEvent(any());
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("ClickHouse 写入失败不 ack，等待 Kafka 重试")
    void 写入失败不ack() {
        when(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(true);
        doThrow(new IllegalStateException("clickhouse down"))
                .when(clickHouseClient).insertEvent(any());

        consumer.onEvent(payload(), acknowledgment);

        verify(acknowledgment, never()).acknowledge();
        // 失败后必须释放去重键，否则 Kafka 重试会被误判为重复事件
        verify(redis).delete(startsWith("evt:"));
    }

    @Test
    @DisplayName("非法 payload 不 ack")
    void 非法payload不ack() {
        consumer.onEvent("not-json", acknowledgment);

        verify(acknowledgment, never()).acknowledge();
    }

    private String payload() {
        return EventEnvelope.create(
                "feed_click",
                1L,
                "s1",
                "post",
                2L,
                "2026-12-03T18:00:00",
                null,
                Map.of("postId", 2),
                "trace-1"
        ).toJson();
    }
}
