-- ============================================================================
-- ClickHouse 初始化：事件明细 + 分钟指标物化视图
--
-- 由 docker-entrypoint-initdb.d 在容器首次启动时执行。
-- 只建库/表/视图，不建用户、不写密码 —— 凭证走环境变量。
--
-- 设计说明见 docs/数据平台改造方案.md §5.2
-- ============================================================================

CREATE DATABASE IF NOT EXISTS youwu;

-- ----------------------------------------------------------------------------
-- 事件明细
--   · 按月分区，避免分区过多；TTL 180 天
--   · ORDER BY 前缀对应最常用过滤：事件类型 -> 日期 -> 用户 -> 时间
-- ============================================================================
CREATE TABLE IF NOT EXISTS youwu.events
(
    event_id    UUID,
    event_type  LowCardinality(String),
    user_id     UInt64,
    session_id  String,
    entity_type LowCardinality(String),
    entity_id   UInt64,
    occurred_at DateTime64(3, 'Asia/Shanghai'),
    received_at DateTime64(3, 'Asia/Shanghai'),
    dt          Date DEFAULT toDate(occurred_at),
    amount      Decimal(10, 2) DEFAULT 0,
    props       String,
    trace_id    String
)
ENGINE = MergeTree
PARTITION BY toYYYYMM(dt)
ORDER BY (event_type, dt, user_id, occurred_at)
TTL dt + INTERVAL 180 DAY;

-- ----------------------------------------------------------------------------
-- 分钟指标：AggregatingMergeTree 存聚合状态，查询时用 sumMerge / uniqMerge
-- ============================================================================
CREATE TABLE IF NOT EXISTS youwu.metrics_1m
(
    metric LowCardinality(String),
    minute DateTime('Asia/Shanghai'),
    dim    LowCardinality(String),
    value  AggregateFunction(sum, Decimal(18, 2)),
    cnt    AggregateFunction(count, UInt64),
    uv     AggregateFunction(uniq, UInt64)
)
ENGINE = AggregatingMergeTree
PARTITION BY toYYYYMM(minute)
ORDER BY (metric, minute, dim);

-- ----------------------------------------------------------------------------
-- 物化视图：插入事件时自动按分钟聚合，不需要 Flink 也能做到秒级指标
-- ============================================================================
CREATE MATERIALIZED VIEW IF NOT EXISTS youwu.events_to_metrics_1m
TO youwu.metrics_1m
AS
SELECT
    event_type                   AS metric,
    toStartOfMinute(occurred_at) AS minute,
    ''                           AS dim,
    sumState(toDecimal64(amount, 2)) AS value,
    countState()                     AS cnt,
    uniqState(user_id)               AS uv
FROM youwu.events
GROUP BY metric, minute;
