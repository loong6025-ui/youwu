package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 事务性发件箱记录。
 *
 * 普通 MySQL 表，不是消息队列。业务事务写业务表 + 本表，
 * 发布器再把 status=0 的行发到 Kafka。
 */
@Data
@TableName("outbox")
public class OutboxEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String eventId;

    private String eventType;

    /** Kafka key，通常为 userId；同一用户的事件进同一分区，保证顺序 */
    private String partitionKey;

    /** 完整事件信封 JSON */
    private String payload;

    private Integer status;

    private Integer retryCount;

    private LocalDateTime nextRetryAt;

    private LocalDateTime createdAt;

    private LocalDateTime sentAt;

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_SENT = 1;
    public static final int STATUS_FAILED = 2;
}
