package com.example.youwu.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.youwu.data.ClickHouseClient;
import com.example.youwu.data.metric.MetricCache;
import com.example.youwu.entity.MetricDef;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.MetricDefMapper;
import com.example.youwu.vo.MetricDefVO;
import com.example.youwu.vo.MetricPoint;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 指标查询服务。
 *
 * 只允许按 metric_def 里的 code 查，SQL 模板预定义、参数绑定；
 * Agent 和看板都不能自由写 SQL。
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.clickhouse.enabled", havingValue = "true")
public class MetricService {

    private static final List<String> OVERVIEW_CODES = List.of(
            "dau", "pv", "post_cnt", "order_cnt", "gmv", "feed_ctr", "ai_call_cnt"
    );

    private final MetricDefMapper metricDefMapper;
    private final ClickHouseClient clickHouseClient;
    private final MetricCache metricCache;

    @Value("${app.metric.cache-ttl-seconds:60}")
    private long cacheTtlSeconds = 60;

    private volatile Map<String, MetricDef> definitions = Map.of();

    @PostConstruct
    public void reloadDefinitions() {
        List<MetricDef> list = metricDefMapper.selectList(
                new LambdaQueryWrapper<MetricDef>().eq(MetricDef::getStatus, 1));
        Map<String, MetricDef> map = new HashMap<>();
        for (MetricDef def : list) {
            map.put(def.getCode(), def);
        }
        this.definitions = Map.copyOf(map);
        log.info("加载指标字典: {} 个", map.size());
    }

    public List<MetricDefVO> listDefinitions() {
        return definitions.values().stream()
                .sorted(Comparator.comparing(MetricDef::getCode))
                .map(MetricDefVO::from)
                .toList();
    }

    public List<MetricPoint> query(String code, LocalDate start, LocalDate end) {
        validateRange(start, end);
        MetricDef def = definitions.get(code);
        if (def == null) {
            throw BizException.notFound("指标不存在: " + code);
        }

        LocalDateTime from = start.atStartOfDay();
        LocalDateTime to = end.plusDays(1).atStartOfDay();
        int version = def.getVersion() == null ? 0 : def.getVersion();
        String cacheKey = "metric:" + code + ":" + start + ":" + end + ":v" + version;

        return metricCache.getOrLoad(cacheKey, Duration.ofSeconds(cacheTtlSeconds), () -> {
            Map<String, Object> params = Map.of("start", from, "end", to);
            List<Map<String, Object>> rows =
                    clickHouseClient.queryForList(def.getSqlTemplate(), params);
            return rows.stream().map(this::toPoint).toList();
        });
    }

    /**
     * 看板一页所需的指标。不同指标 key 不同，可以并行回源；
     * 单个指标失败不影响其他指标。
     */
    public Map<String, List<MetricPoint>> overview(LocalDate start, LocalDate end) {
        validateRange(start, end);
        Map<String, CompletableFuture<List<MetricPoint>>> futures = new LinkedHashMap<>();
        for (String code : OVERVIEW_CODES) {
            futures.put(code, CompletableFuture.supplyAsync(() -> query(code, start, end)));
        }

        Map<String, List<MetricPoint>> result = new LinkedHashMap<>();
        for (Map.Entry<String, CompletableFuture<List<MetricPoint>>> entry : futures.entrySet()) {
            try {
                result.put(entry.getKey(), entry.getValue().join());
            } catch (Exception e) {
                log.warn("指标查询失败 code={}", entry.getKey(), e);
                result.put(entry.getKey(), List.of());
            }
        }
        return result;
    }

    private void validateRange(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw BizException.badRequest("start/end 不能为空");
        }
        if (end.isBefore(start)) {
            throw BizException.badRequest("end 不能早于 start");
        }
        if (ChronoUnit.DAYS.between(start, end) > 31) {
            throw BizException.badRequest("时间范围最多 31 天");
        }
    }

    private MetricPoint toPoint(Map<String, Object> row) {
        Object dt = row.get("dt");
        Object value = row.get("value");
        BigDecimal number;
        if (value == null) {
            number = BigDecimal.ZERO;
        } else if (value instanceof BigDecimal decimal) {
            number = decimal;
        } else {
            number = new BigDecimal(value.toString());
        }
        return new MetricPoint(dt == null ? "" : dt.toString(), number);
    }
}
