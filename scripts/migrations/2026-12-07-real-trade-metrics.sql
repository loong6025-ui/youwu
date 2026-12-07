-- ============================================================================
-- 2026-12-07：交易指标改为只统计真实业务事件
--
-- 背景：
--   scripts/seed-clickhouse.sql 会写入 100 万条压测事件，其中包含
--   order_paid。这些数据用于验证 ClickHouse 在百万级数据下的查询性能，
--   不是真实成交，不能进入 GMV / 订单数 / 支付转化率。
--
-- 口径：
--   真实业务事件由 Outbox → Kafka → ClickHouse 产生，trace_id 为空或业务 trace；
--   压测事件的 trace_id 固定以 seed- 开头，这里显式排除。
--
-- 同时把 version 从 1 升到 2：MetricService 的缓存 key 含 version，
-- 不升版本会让旧的合成 GMV 在 Redis 里继续命中最多 60 秒。
--
-- 执行：
--   mysql -uroot -p --default-character-set=utf8mb4 youwu < scripts/migrations/2026-12-07-real-trade-metrics.sql
-- ============================================================================

SET NAMES utf8mb4;

UPDATE `metric_def`
SET `description`  = '成功支付的订单数（只统计真实业务事件）',
    `definition`   = 'order_paid 事件总数；排除 trace_id 以 seed- 开头的压测数据',
    `sql_template` = 'SELECT toDate(occurred_at) AS dt, count() AS value FROM youwu.events WHERE event_type = ''order_paid'' AND trace_id NOT LIKE ''seed-%'' AND occurred_at >= :start AND occurred_at < :end GROUP BY dt ORDER BY dt',
    `version`      = 2
WHERE `code` = 'order_cnt'
  AND `version` = 1;

UPDATE `metric_def`
SET `description`  = '已支付订单金额之和（只统计真实业务事件）',
    `definition`   = 'order_paid 事件的 amount 求和；排除 trace_id 以 seed- 开头的压测数据',
    `sql_template` = 'SELECT toDate(occurred_at) AS dt, sum(amount) AS value FROM youwu.events WHERE event_type = ''order_paid'' AND trace_id NOT LIKE ''seed-%'' AND occurred_at >= :start AND occurred_at < :end GROUP BY dt ORDER BY dt',
    `version`      = 2
WHERE `code` = 'gmv'
  AND `version` = 1;

UPDATE `metric_def`
SET `description`  = '支付订单数 / 创建订单数（只统计真实业务事件）',
    `definition`   = 'order_paid 事件数 / order_created 事件数；排除 trace_id 以 seed- 开头的压测数据',
    `sql_template` = 'SELECT toDate(occurred_at) AS dt, countIf(event_type = ''order_paid'') / nullIf(countIf(event_type = ''order_created''), 0) AS value FROM youwu.events WHERE event_type IN (''order_paid'', ''order_created'') AND trace_id NOT LIKE ''seed-%'' AND occurred_at >= :start AND occurred_at < :end GROUP BY dt ORDER BY dt',
    `version`      = 2
WHERE `code` = 'pay_rate'
  AND `version` = 1;
