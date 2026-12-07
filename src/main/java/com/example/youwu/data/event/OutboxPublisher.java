package com.example.youwu.data.event;

import com.example.youwu.data.KafkaTopics;
import com.example.youwu.entity.OutboxEvent;
import com.example.youwu.mapper.OutboxMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Outbox 发布器。
 *
 * 每 1 秒扫一批待发送事件，发 Kafka，成功标记、失败退避重试。
 *
 * 取舍：这里把“查 outbox + 发 Kafka + 更新状态”放在同一个事务里，
 * 发布期间会持有行锁。演示规模没问题；生产更常见的做法是
 * 先 claim 一批（提交），再发送，再回写，或者直接用 CDC 读 binlog。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisher {

    private final OutboxMapper outboxMapper;
    private final EventPublisher eventPublisher;
    private final int batchSize;
    private final int maxRetry;

    public OutboxPublisher(OutboxMapper outboxMapper,
                           EventPublisher eventPublisher,
                           @Value("${app.outbox.batch-size:100}") int batchSize,
                           @Value("${app.outbox.max-retry:5}") int maxRetry) {
        this.outboxMapper = outboxMapper;
        this.eventPublisher = eventPublisher;
        this.batchSize = batchSize;
        this.maxRetry = maxRetry;
    }

    @Scheduled(fixedDelayString = "${app.outbox.publish-interval-ms:1000}")
    @Transactional
    public void publishBatch() {
        List<OutboxEvent> events = outboxMapper.selectPending(batchSize);
        if (events.isEmpty()) {
            return;
        }

        for (OutboxEvent event : events) {
            try {
                eventPublisher.publish(KafkaTopics.EVENTS, event.getPartitionKey(), event.getPayload());
                outboxMapper.markSent(event.getId());
            } catch (Exception e) {
                int retry = event.getRetryCount() == null ? 1 : event.getRetryCount() + 1;
                int delaySeconds = Math.min(300, 10 * retry);
                outboxMapper.markRetry(event.getId(), delaySeconds, maxRetry);
                log.warn("outbox 发送失败 id={} eventType={} retry={} nextDelay={}s",
                        event.getId(), event.getEventType(), retry, delaySeconds, e);
            }
        }
    }
}
