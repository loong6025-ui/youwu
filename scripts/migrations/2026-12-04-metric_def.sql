-- ============================================================================
-- 2026-12-04：指标字典 metric_def
--
-- 一个指标一个 code、一个口径、一个 SQL 模板、一个 owner、一个版本。
-- Agent 只能按 code 查，不能自由写 SQL。
-- ============================================================================

SET NAMES utf8mb4;

DROP TABLE IF EXISTS `metric_def`;
CREATE TABLE `metric_def`
(
    `id`           BIGINT PRIMARY KEY AUTO_INCREMENT,
    `code`         VARCHAR(64)  NOT NULL COMMENT '指标编码，如 gmv',
    `name`         VARCHAR(64)  NOT NULL,
    `description`  VARCHAR(255)          DEFAULT NULL,
    `definition`   TEXT         NOT NULL COMMENT '业务口径，人话',
    `sql_template` TEXT         NOT NULL COMMENT '预定义 SQL 模板，只允许 :start/:end 参数',
    `grain`        VARCHAR(16)  NOT NULL DEFAULT 'day',
    `dimensions`   JSON                  DEFAULT NULL,
    `unit`         VARCHAR(16)           DEFAULT NULL,
    `owner`        VARCHAR(64)           DEFAULT NULL,
    `version`      INT          NOT NULL DEFAULT 1,
    `status`       TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_code_version` (`code`, `version`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='指标字典';

INSERT IGNORE INTO `metric_def`
(`code`, `name`, `description`, `definition`, `sql_template`, `grain`, `dimensions`, `unit`, `owner`, `version`, `status`)
VALUES
('dau', '日活跃用户数', '按天去重的访问用户数',
 '当天有 app_open 事件的去重 user_id 数',
 'SELECT toDate(minute) AS dt, uniqMerge(uv) AS value FROM youwu.metrics_1m WHERE metric = ''app_open'' AND minute >= :start AND minute < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '人', 'data-platform', 1, 1),

('pv', '浏览量', '信息流曝光次数',
 'feed_impression 事件总数',
 'SELECT toDate(minute) AS dt, countMerge(cnt) AS value FROM youwu.metrics_1m WHERE metric = ''feed_impression'' AND minute >= :start AND minute < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '次', 'data-platform', 1, 1),

('post_cnt', '发帖数', '成功发布的帖子数',
 'post_created 事件总数',
 'SELECT toDate(minute) AS dt, countMerge(cnt) AS value FROM youwu.metrics_1m WHERE metric = ''post_created'' AND minute >= :start AND minute < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '条', 'data-platform', 1, 1),

('order_cnt', '支付订单数', '成功支付的订单数（只统计真实业务事件）',
 'order_paid 事件总数；排除 trace_id 以 seed- 开头的压测数据',
 'SELECT toDate(occurred_at) AS dt, count() AS value FROM youwu.events WHERE event_type = ''order_paid'' AND trace_id NOT LIKE ''seed-%'' AND occurred_at >= :start AND occurred_at < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '单', 'data-platform', 2, 1),

('gmv', '成交额', '已支付订单金额之和（只统计真实业务事件）',
 'order_paid 事件的 amount 求和；排除 trace_id 以 seed- 开头的压测数据',
 'SELECT toDate(occurred_at) AS dt, sum(amount) AS value FROM youwu.events WHERE event_type = ''order_paid'' AND trace_id NOT LIKE ''seed-%'' AND occurred_at >= :start AND occurred_at < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '元', 'data-platform', 2, 1),

('feed_ctr', '信息流点击率', '点击 / 曝光',
 'feed_click 事件数 / feed_impression 事件数',
 'SELECT toDate(minute) AS dt, countMergeIf(cnt, metric = ''feed_click'') / nullIf(countMergeIf(cnt, metric = ''feed_impression''), 0) AS value FROM youwu.metrics_1m WHERE metric IN (''feed_click'', ''feed_impression'') AND minute >= :start AND minute < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '%', 'data-platform', 1, 1),

('ai_call_cnt', 'AI 调用次数', '物灵/数据 Agent 的对话次数',
 'ai_chat_started 事件总数',
 'SELECT toDate(minute) AS dt, countMerge(cnt) AS value FROM youwu.metrics_1m WHERE metric = ''ai_chat_started'' AND minute >= :start AND minute < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '次', 'data-platform', 1, 1),

('pay_rate', '支付转化率', '支付订单数 / 创建订单数（只统计真实业务事件）',
 'order_paid 事件数 / order_created 事件数；排除 trace_id 以 seed- 开头的压测数据',
 'SELECT toDate(occurred_at) AS dt, countIf(event_type = ''order_paid'') / nullIf(countIf(event_type = ''order_created''), 0) AS value FROM youwu.events WHERE event_type IN (''order_paid'', ''order_created'') AND trace_id NOT LIKE ''seed-%'' AND occurred_at >= :start AND occurred_at < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '%', 'data-platform', 2, 1);
