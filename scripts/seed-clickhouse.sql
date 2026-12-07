-- ============================================================================
-- 合成事件数据：100 万条，覆盖最近 7 天、4 种流量事件、约 1 万个用户
--
-- ★ 只生成流量事件，不生成 order_paid。
--   交易指标（GMV / 支付订单数 / 支付转化率）必须由真实下单、支付流程
--   经 Outbox → Kafka → ClickHouse 产生，不能靠 seed 数据"做出来"。
--   否则看板上的成交额和 MySQL 订单表对不上，GMV 对账规则也失去意义。
--
-- 用途：
--   · 验证 ClickHouse 物化视图与指标查询在百万级数据下的表现
--   · 给 PV / DAU / CTR 等流量指标提供可演示的数据
--
-- 可重复执行：先清空 events / metrics_1m，再重新生成。
-- 执行：
--   ./scripts/seed-clickhouse.sh
-- ============================================================================

TRUNCATE TABLE youwu.events;
TRUNCATE TABLE youwu.metrics_1m;

INSERT INTO youwu.events
(event_id, event_type, user_id, session_id, entity_type, entity_id,
 occurred_at, received_at, amount, props, trace_id)
SELECT
    generateUUIDv4() AS event_id,
    arrayElement(['app_open', 'feed_impression', 'feed_click', 'post_created'],
                 1 + (number % 4)) AS event_type,
    -- 用 cityHash64 打散，避免 user_id 与 event_type 相关
    1 + (cityHash64(number) % 10000) AS user_id,
    concat('s-', toString(cityHash64(number + 1) % 5000)) AS session_id,
    'seed' AS entity_type,
    cityHash64(number + 2) % 5000 AS entity_id,
    toDateTime64(now() - toIntervalSecond(number % 604800), 3, 'Asia/Shanghai') AS occurred_at,
    now() AS received_at,
    toDecimal64(0, 2) AS amount,
    '{}' AS props,
    concat('seed-', toString(number)) AS trace_id
FROM numbers(1000000);

SELECT 'events_total' AS metric, count() AS value FROM youwu.events;
SELECT 'metrics_1m_rows' AS metric, count() AS value FROM youwu.metrics_1m;
