package com.example.youwu.data;

/**
 * Kafka topic 常量。
 *
 * 单一事件主题 + 死信主题：所有事件共用一套信封（event_id/event_type/...），
 * 下游按 event_type 分流，避免每加一种事件就新建 topic。
 */
public final class KafkaTopics {

    public static final String EVENTS = "youwu.events";
    public static final String EVENTS_DLQ = "youwu.events.dlq";

    private KafkaTopics() {
    }
}
