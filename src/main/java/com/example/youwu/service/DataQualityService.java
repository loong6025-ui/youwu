package com.example.youwu.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.youwu.data.ClickHouseClient;
import com.example.youwu.entity.DqResult;
import com.example.youwu.entity.DqRule;
import com.example.youwu.mapper.DqResultMapper;
import com.example.youwu.mapper.DqRuleMapper;
import com.example.youwu.mapper.TradeOrderMapper;
import com.example.youwu.vo.DqResultVO;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据质量：新鲜度、事件量、重复率、GMV 对账。
 *
 * 规则和目标配置在 MySQL `dq_rule`，每次运行把结果写入 `dq_result`；
 * 数据 Agent 和看板都消费同一份结果，避免"Agent 说没问题、看板说有问题"。
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.clickhouse.enabled", havingValue = "true")
public class DataQualityService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ClickHouseClient clickHouseClient;
    private final TradeOrderMapper tradeOrderMapper;
    private final DqRuleMapper dqRuleMapper;
    private final DqResultMapper dqResultMapper;

    @Transactional
    public List<DqResultVO> run(LocalDate date) {
        List<DqRule> rules = dqRuleMapper.selectList(
                new LambdaQueryWrapper<DqRule>().eq(DqRule::getStatus, 1));
        List<DqResultVO> results = new ArrayList<>();
        for (DqRule rule : rules) {
            DqResult result;
            try {
                result = check(rule, date);
            } catch (Exception e) {
                log.warn("数据质量规则执行失败 rule={}", rule.getCode(), e);
                result = result(rule, date, "FAIL", "ERROR", "-", e.getMessage());
            }
            dqResultMapper.insert(result);
            results.add(DqResultVO.from(result));
        }
        return results;
    }

    public List<DqResultVO> latest() {
        return dqResultMapper.selectList(new LambdaQueryWrapper<DqResult>()
                        .orderByDesc(DqResult::getCheckedAt)
                        .last("LIMIT 20"))
                .stream().map(DqResultVO::from).toList();
    }

    /**
     * 给数据 Agent 的即时摘要，不落库；跑规则时用 run()。
     */
    public Map<String, Object> summary(LocalDate date) {
        LocalDateTime from = date.atStartOfDay();
        LocalDateTime to = date.plusDays(1).atStartOfDay();

        Object latest = firstValue(clickHouseClient.queryForList(
                "SELECT max(received_at) AS latest FROM youwu.events"));
        Object eventCount = firstValue(clickHouseClient.queryForList(
                "SELECT count() AS cnt FROM youwu.events WHERE occurred_at >= ? AND occurred_at < ?",
                from, to));
        Object duplicates = firstValue(clickHouseClient.queryForList(
                "SELECT count() - uniqExact(event_id) AS dup FROM youwu.events "
                        + "WHERE occurred_at >= ? AND occurred_at < ?",
                from, to));
        Object chGmvValue = firstValue(clickHouseClient.queryForList(
                "SELECT sum(amount) AS gmv FROM youwu.events "
                        + "WHERE event_type = 'order_paid' "
                        + "AND trace_id NOT LIKE 'seed-%' "
                        + "AND occurred_at >= ? AND occurred_at < ?",
                from, to));

        BigDecimal chGmv = toBigDecimal(chGmvValue);
        BigDecimal mysqlGmv = tradeOrderMapper.sumPaidAmount(from, to);
        BigDecimal diff = chGmv.subtract(mysqlGmv);

        Long freshnessSeconds = null;
        if (latest != null) {
            LocalDateTime latestTime = toLocalDateTime(latest);
            if (latestTime != null) {
                freshnessSeconds = Math.max(0, Duration.between(latestTime, LocalDateTime.now()).getSeconds());
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", date.toString());
        result.put("latest_event_at", latest == null ? null : latest.toString());
        result.put("freshness_seconds", freshnessSeconds);
        result.put("event_count", toLong(eventCount));
        result.put("duplicate_count", toLong(duplicates));
        result.put("clickhouse_gmv", chGmv);
        result.put("mysql_gmv", mysqlGmv);
        result.put("gmv_diff", diff);
        return result;
    }

    private DqResult check(DqRule rule, LocalDate date) {
        Map<String, Object> config = config(rule.getConfig());
        LocalDateTime from = date.atStartOfDay();
        LocalDateTime to = date.plusDays(1).atStartOfDay();

        return switch (rule.getRuleType()) {
            case "freshness" -> {
                Object latest = firstValue(clickHouseClient.queryForList(
                        "SELECT max(received_at) AS latest FROM youwu.events"));
                LocalDateTime latestTime = toLocalDateTime(latest);
                long seconds = latestTime == null
                        ? Long.MAX_VALUE
                        : Math.max(0, Duration.between(latestTime, LocalDateTime.now()).getSeconds());
                long maxAge = num(config, "maxAgeSeconds", 600);
                String status = seconds <= maxAge ? "PASS"
                        : seconds <= maxAge * 2 ? "WARN" : "FAIL";
                yield result(rule, date, status, seconds + "s", "<= " + maxAge + "s",
                        "最新事件时间：" + latest);
            }
            case "volume" -> {
                long todayCount = toLong(firstValue(clickHouseClient.queryForList(
                        "SELECT count() AS cnt FROM youwu.events "
                                + "WHERE toDate(occurred_at) = toDate(?)", date)));
                long avgCount = toLong(firstValue(clickHouseClient.queryForList(
                        "SELECT count() / 7 AS avg FROM youwu.events "
                                + "WHERE toDate(occurred_at) >= toDate(?) "
                                + "AND toDate(occurred_at) < toDate(?)",
                        date.minusDays(7), date)));
                double ratio = avgCount == 0 ? 0 : Math.abs(todayCount - avgCount) / (double) avgCount;
                double tolerance = numDouble(config, "tolerance", 0.3);
                String status = ratio <= tolerance ? "PASS"
                        : ratio <= tolerance * 2 ? "WARN" : "FAIL";
                yield result(rule, date, status,
                        "today=" + todayCount + ", avg7d=" + avgCount,
                        "deviation <= " + (int) (tolerance * 100) + "%",
                        "今日事件量与过去 7 天均值比较");
            }
            case "duplicate" -> {
                List<Map<String, Object>> rows = clickHouseClient.queryForList(
                        "SELECT count() AS cnt, count() - uniqExact(event_id) AS dup "
                                + "FROM youwu.events "
                                + "WHERE occurred_at >= ? AND occurred_at < ?",
                        from, to);
                Map<String, Object> row = rows.isEmpty() ? Map.of() : rows.get(0);
                long total = rowLong(row, "cnt");
                long dup = rowLong(row, "dup");
                double rate = total == 0 ? 0 : dup / (double) total;
                double maxRate = numDouble(config, "maxRate", 0.001);
                String status = rate <= maxRate ? "PASS"
                        : rate <= maxRate * 2 ? "WARN" : "FAIL";
                yield result(rule, date, status,
                        "duplicates=" + dup + ", total=" + total,
                        "rate <= " + (maxRate * 100) + "%",
                        "按 event_id 统计重复事件");
            }
            case "reconcile" -> {
                Map<String, Object> summary = summary(date);
                BigDecimal diff = (BigDecimal) summary.get("gmv_diff");
                BigDecimal abs = diff.abs();
                BigDecimal maxDiff = BigDecimal.valueOf(numDouble(config, "maxDiff", 0.01));
                String status = abs.compareTo(maxDiff) <= 0 ? "PASS"
                        : abs.compareTo(maxDiff.multiply(BigDecimal.valueOf(100))) <= 0 ? "WARN" : "FAIL";
                yield result(rule, date, status,
                        "diff=" + diff,
                        "abs(diff) <= " + maxDiff,
                        "ClickHouse GMV=" + summary.get("clickhouse_gmv")
                                + ", MySQL GMV=" + summary.get("mysql_gmv"));
            }
            default -> result(rule, date, "FAIL", "-", "-", "未知规则类型：" + rule.getRuleType());
        };
    }

    private DqResult result(DqRule rule, LocalDate date, String status,
                            String actual, String expected, String detail) {
        DqResult result = new DqResult();
        result.setRuleCode(rule.getCode());
        result.setCheckDate(date);
        result.setStatus(status);
        result.setActualValue(actual);
        result.setExpectedValue(expected);
        result.setDetail(detail);
        return result;
    }

    private Map<String, Object> config(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private long num(Map<String, Object> config, String key, long fallback) {
        Object value = config.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return value == null ? fallback : Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private double numDouble(Map<String, Object> config, String key, double fallback) {
        Object value = config.get(key);
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return value == null ? fallback : Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private long rowLong(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return value == null ? 0 : Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private Object firstValue(List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty() || rows.get(0).isEmpty()) {
            return null;
        }
        return rows.get(0).values().iterator().next();
    }

    private long toLong(Object value) {
        if (value == null) {
            return 0;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    private LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        try {
            return LocalDateTime.parse(value.toString().replace(' ', 'T'));
        } catch (Exception e) {
            return null;
        }
    }
}
