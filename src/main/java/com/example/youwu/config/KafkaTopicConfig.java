package com.example.youwu.config;

import com.example.youwu.data.KafkaTopics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Kafka topic 自动创建。
 *
 * 默认关闭：Kafka 没起时不必让应用去连 broker。
 * 起好 Kafka 后把 KAFKA_ENABLED=true，应用启动时会创建 topic。
 *
 * 分区数 3 是演示规模；生产要按吞吐和消费者并行度重新算。
 * 副本数 1 是因为 compose 只有单 broker，不承诺高可用。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
public class KafkaTopicConfig {

    @Bean
    public NewTopic youwuEventsTopic() {
        return TopicBuilder.name(KafkaTopics.EVENTS)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic youwuEventsDlqTopic() {
        return TopicBuilder.name(KafkaTopics.EVENTS_DLQ)
                .partitions(1)
                .replicas(1)
                .build();
    }
}
