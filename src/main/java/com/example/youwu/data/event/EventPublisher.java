package com.example.youwu.data.event;

/**
 * 事件发布抽象。
 *
 * Outbox 发布器和 /api/track 都依赖这个接口，而不是直接依赖 KafkaTemplate。
 * 好处：
 *   1. 单元测试可以 mock 它，不需要真的 Kafka
 *   2. 以后要换 RocketMQ / Pulsar，只改实现类
 */
public interface EventPublisher {

    void publish(String topic, String key, String payload);
}
