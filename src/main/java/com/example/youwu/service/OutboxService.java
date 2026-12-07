package com.example.youwu.service;

import com.example.youwu.data.event.EventEnvelope;
import com.example.youwu.entity.OutboxEvent;
import com.example.youwu.mapper.OutboxMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 写入 Outbox。
 *
 * ★ Propagation.MANDATORY：
 *   强制要求调用方已经处在事务里。业务数据和 outbox 必须同生共死，
 *   如果哪天有人在事务外调用，这里直接报错，而不是悄悄产生一条
 *   “业务失败但事件还在”的脏数据。
 */
@Service
@RequiredArgsConstructor
public class OutboxService {

    private final OutboxMapper outboxMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String eventType,
                       Long userId,
                       String entityType,
                       Long entityId,
                       BigDecimal amount,
                       Map<String, Object> props) {
        EventEnvelope envelope = EventEnvelope.create(
                eventType,
                userId,
                "",
                entityType,
                entityId,
                LocalDateTime.now().toString(),
                amount,
                props,
                MDC.get("traceId")
        );

        OutboxEvent event = new OutboxEvent();
        event.setEventId(envelope.eventId());
        event.setEventType(eventType);
        event.setPartitionKey(String.valueOf(envelope.userId()));
        event.setPayload(envelope.toJson());
        event.setStatus(OutboxEvent.STATUS_PENDING);
        event.setRetryCount(0);
        event.setNextRetryAt(LocalDateTime.now());
        outboxMapper.insert(event);
    }
}
