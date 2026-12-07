package com.example.youwu.data.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Kafka 实现。
 *
 * 同步等待 broker ack（最多 3 秒）：
 *   - Outbox 发布器需要知道“到底发成功没有”，才能决定标记已发送还是重试
 *   - /api/track 是遥测，调用方可以接受失败；TrackService 会自己 catch
 *
 * 生产环境可以把超时、重试、批量发送做成配置；这里先保持可读。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaEventPublisher implements EventPublisher {

    // Spring Boot 自动配置的 KafkaTemplate 泛型是通配符，直接注入
    // KafkaTemplate<String,String> 会因泛型不匹配而找不到 Bean。
    // 这里用原始类型；实际 key/value 由 StringSerializer 保证是 String。
    @SuppressWarnings("rawtypes")
    private final KafkaTemplate kafkaTemplate;

    @Override
    @SuppressWarnings("unchecked")
    public void publish(String topic, String key, String payload) {
        try {
            kafkaTemplate.send(topic, key, payload).get(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Kafka 发送被中断: topic=" + topic, e);
        } catch (Exception e) {
            throw new IllegalStateException("Kafka 发送失败: topic=" + topic + ", key=" + key, e);
        }
    }
}
