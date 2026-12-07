package com.example.youwu.data.event;

import com.example.youwu.data.ClickHouseClient;
import com.example.youwu.data.KafkaTopics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Kafka 事件消费者。
 *
 * 语义：at-least-once
 *   - 处理成功后才 ack
 *   - Redis SETNX event_id 去重，重复消息直接 ack 跳过
 *   - ClickHouse 写入失败就不 ack，让 Kafka 重试
 *
 * 为什么用 event_id 去重：Kafka 只保证“至少一次”，
 * Outbox 重发、消费者重启都可能产生重复消息。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = {"app.kafka.enabled", "app.clickhouse.enabled"}, havingValue = "true")
public class EventConsumer {

    private final StringRedisTemplate redis;
    private final ClickHouseClient clickHouseClient;

    @KafkaListener(topics = KafkaTopics.EVENTS, groupId = "${KAFKA_CONSUMER_GROUP:youwu-metrics}")
    public void onEvent(String payload, Acknowledgment ack) {
        EventEnvelope event;
        try {
            event = EventEnvelope.fromJson(payload);
        } catch (Exception e) {
            log.error("事件反序列化失败 payload={}", payload, e);
            return;
        }

        String dedupKey = "evt:" + event.eventId();
        try {
            Boolean first = redis.opsForValue().setIfAbsent(dedupKey, "1", Duration.ofHours(24));
            if (Boolean.FALSE.equals(first)) {
                ack.acknowledge();
                return;
            }

            try {
                clickHouseClient.insertEvent(event);
                ack.acknowledge();
            } catch (Exception e) {
                // 写入失败必须把去重键删掉，否则重试会被误判为重复事件而跳过
                redis.delete(dedupKey);
                throw e;
            }
        } catch (Exception e) {
            // 不 ack：让 Kafka 重试；多次失败后由容器的错误处理器接管
            log.error("事件消费失败 payload={}", payload, e);
        }
    }
}
