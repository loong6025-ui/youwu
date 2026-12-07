-- ============================================================================
-- 2026-12-07：评论 + 数据质量规则/结果
-- ============================================================================

SET NAMES utf8mb4;

DROP TABLE IF EXISTS `comment`;
CREATE TABLE `comment`
(
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `post_id`     BIGINT       NOT NULL,
    `user_id`     BIGINT       NOT NULL,
    `content`     VARCHAR(500) NOT NULL,
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '1正常 2已删除',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY `idx_post_time` (`post_id`, `create_time`),
    KEY `idx_user` (`user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='帖子评论';

DROP TABLE IF EXISTS `dq_rule`;
CREATE TABLE `dq_rule`
(
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `code`        VARCHAR(64)  NOT NULL,
    `name`        VARCHAR(128) NOT NULL,
    `target`      VARCHAR(64)  NOT NULL,
    `rule_type`   VARCHAR(32)  NOT NULL COMMENT 'freshness/volume/duplicate/reconcile',
    `config`      JSON         NOT NULL,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_code` (`code`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='数据质量规则';

INSERT IGNORE INTO `dq_rule` (`code`, `name`, `target`, `rule_type`, `config`, `status`)
VALUES
('events_freshness', '事件新鲜度', 'events', 'freshness', '{"maxAgeSeconds":600}', 1),
('events_volume', '事件量级波动', 'events', 'volume', '{"tolerance":0.3}', 1),
('events_duplicate', '事件重复率', 'events', 'duplicate', '{"maxRate":0.001}', 1),
('gmv_reconcile', 'GMV 对账', 'trade_order', 'reconcile', '{"maxDiff":0.01}', 1);

DROP TABLE IF EXISTS `dq_result`;
CREATE TABLE `dq_result`
(
    `id`             BIGINT PRIMARY KEY AUTO_INCREMENT,
    `rule_code`      VARCHAR(64) NOT NULL,
    `check_date`     DATE        NOT NULL,
    `status`         VARCHAR(16) NOT NULL COMMENT 'PASS/WARN/FAIL',
    `actual_value`   VARCHAR(255)         DEFAULT NULL,
    `expected_value` VARCHAR(255)         DEFAULT NULL,
    `detail`         TEXT,
    `checked_at`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY `idx_rule_date` (`rule_code`, `check_date`),
    KEY `idx_checked` (`checked_at`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='数据质量检查结果';
