-- ============================================================================
-- 2026-12-03：事务性发件箱 outbox
-- ============================================================================

DROP TABLE IF EXISTS `outbox`;

CREATE TABLE `outbox`
(
    `id`            BIGINT PRIMARY KEY AUTO_INCREMENT,
    `event_id`      CHAR(36)    NOT NULL COMMENT '全局事件ID，消费端幂等去重',
    `event_type`    VARCHAR(64) NOT NULL COMMENT '事件类型',
    `partition_key` VARCHAR(64) NOT NULL DEFAULT '' COMMENT 'Kafka key，通常为 userId',
    `payload`       JSON        NOT NULL COMMENT '完整事件信封 JSON',
    `status`        TINYINT     NOT NULL DEFAULT 0 COMMENT '0待发送 1已发送 2失败',
    `retry_count`   INT         NOT NULL DEFAULT 0,
    `next_retry_at` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `created_at`    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `sent_at`       DATETIME             DEFAULT NULL,
    UNIQUE KEY `uk_event_id` (`event_id`),
    KEY `idx_status_next` (`status`, `next_retry_at`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='事务性发件箱';
