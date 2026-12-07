package com.example.youwu.data.event;

import com.example.youwu.data.KafkaTopics;
import com.example.youwu.entity.OutboxEvent;
import com.example.youwu.mapper.OutboxMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

    @Mock
    private OutboxMapper outboxMapper;

    @Mock
    private EventPublisher eventPublisher;

    private OutboxPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new OutboxPublisher(outboxMapper, eventPublisher, 100, 5);
    }

    @Test
    @DisplayName("发送成功 → 标记已发送")
    void 发送成功标记已发送() {
        when(outboxMapper.selectPending(100)).thenReturn(List.of(event(1L, "1", "payload")));

        publisher.publishBatch();

        verify(eventPublisher).publish(KafkaTopics.EVENTS, "1", "payload");
        verify(outboxMapper).markSent(1L);
        verify(outboxMapper, never()).markRetry(anyLong(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("发送失败 → 标记重试（1 次失败，退避 10 秒）")
    void 发送失败标记重试() {
        when(outboxMapper.selectPending(100)).thenReturn(List.of(event(2L, "2", "payload")));
        doThrow(new IllegalStateException("kafka down"))
                .when(eventPublisher).publish(KafkaTopics.EVENTS, "2", "payload");

        publisher.publishBatch();

        verify(outboxMapper).markRetry(2L, 10, 5);
        verify(outboxMapper, never()).markSent(anyLong());
    }

    @Test
    @DisplayName("没有待发送事件时不做任何事")
    void 空批次不做任何事() {
        when(outboxMapper.selectPending(100)).thenReturn(List.of());

        publisher.publishBatch();

        verifyNoInteractions(eventPublisher);
    }

    private OutboxEvent event(Long id, String key, String payload) {
        OutboxEvent event = new OutboxEvent();
        event.setId(id);
        event.setPartitionKey(key);
        event.setPayload(payload);
        event.setRetryCount(0);
        return event;
    }
}
