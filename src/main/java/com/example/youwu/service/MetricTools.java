package com.example.youwu.service;

import com.example.youwu.vo.MetricDefVO;
import com.example.youwu.vo.MetricPoint;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 数据 Agent 的只读工具集。
 *
 * 所有数字都从这里的方法返回，LLM 只负责组织语言；
 * 工具本身不接收 SQL，也不能写数据库。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.clickhouse.enabled", havingValue = "true")
public class MetricTools {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final MetricService metricService;
    private final DataQualityService dataQualityService;
    private final AgentTelemetry telemetry;

    @Tool(name = "listMetrics", description = "列出数据平台当前可用的全部指标，包括编码、名称、单位、口径")
    public String listMetrics() {
        telemetry.toolCalled("listMetrics");
        try {
            return json(metricService.listDefinitions());
        } catch (Exception e) {
            return error("列出指标失败", e);
        }
    }

    @Tool(name = "queryMetric", description = "按指标编码查询指定日期范围的时间序列。指标编码必须来自 listMetrics")
    public String queryMetric(
            @ToolParam(description = "指标编码，例如 gmv、dau、pv、order_cnt") String code,
            @ToolParam(description = "开始日期，格式 yyyy-MM-dd；不传默认 7 天前", required = false) String start,
            @ToolParam(description = "结束日期，格式 yyyy-MM-dd；不传默认今天", required = false) String end) {
        telemetry.toolCalled("queryMetric");
        try {
            LocalDate e = parseDate(end, LocalDate.now());
            LocalDate s = parseDate(start, e.minusDays(6));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("code", code);
            result.put("start", s.toString());
            result.put("end", e.toString());
            result.put("points", metricService.query(code, s, e));
            return json(result);
        } catch (Exception ex) {
            return error("查询指标失败", ex);
        }
    }

    @Tool(name = "compareMetric", description = "对比同一个指标在两个时间区间的总量，返回差值和变化百分比")
    public String compareMetric(
            @ToolParam(description = "指标编码，例如 gmv、order_cnt") String code,
            @ToolParam(description = "区间 A 开始日期 yyyy-MM-dd") String startA,
            @ToolParam(description = "区间 A 结束日期 yyyy-MM-dd") String endA,
            @ToolParam(description = "区间 B 开始日期 yyyy-MM-dd") String startB,
            @ToolParam(description = "区间 B 结束日期 yyyy-MM-dd") String endB) {
        telemetry.toolCalled("compareMetric");
        try {
            BigDecimal a = sum(metricService.query(code, LocalDate.parse(startA), LocalDate.parse(endA)));
            BigDecimal b = sum(metricService.query(code, LocalDate.parse(startB), LocalDate.parse(endB)));
            BigDecimal delta = a.subtract(b);
            BigDecimal percent = b.signum() == 0
                    ? BigDecimal.ZERO
                    : delta.multiply(BigDecimal.valueOf(100))
                    .divide(b, 2, RoundingMode.HALF_UP);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("code", code);
            result.put("periodA", startA + "~" + endA);
            result.put("periodB", startB + "~" + endB);
            result.put("totalA", a);
            result.put("totalB", b);
            result.put("delta", delta);
            result.put("deltaPercent", percent);
            return json(result);
        } catch (Exception ex) {
            return error("对比指标失败", ex);
        }
    }

    @Tool(name = "checkDataQuality", description = "检查数据新鲜度、事件量、重复事件和 GMV 对账差额")
    public String checkDataQuality() {
        telemetry.toolCalled("checkDataQuality");
        try {
            return json(dataQualityService.summary(LocalDate.now()));
        } catch (Exception e) {
            return error("数据质量检查失败", e);
        }
    }

    @Tool(name = "draftWeeklyReport", description = "根据指标和数据质量生成一份中文数据周报草稿；只返回草稿，不发布")
    public String draftWeeklyReport(
            @ToolParam(description = "开始日期 yyyy-MM-dd；不传默认 7 天前", required = false) String start,
            @ToolParam(description = "结束日期 yyyy-MM-dd；不传默认今天", required = false) String end) {
        telemetry.toolCalled("draftWeeklyReport");
        LocalDate e = parseDate(end, LocalDate.now());
        LocalDate s = parseDate(start, e.minusDays(6));
        return weeklyReport(s, e);
    }

    /** 规则降级模式也复用这份确定性周报 */
    public String weeklyReport(LocalDate start, LocalDate end) {
        try {
            Map<String, List<MetricPoint>> overview = metricService.overview(start, end);
            Map<String, MetricDefVO> defs = metricService.listDefinitions().stream()
                    .collect(Collectors.toMap(MetricDefVO::code, Function.identity()));

            StringBuilder report = new StringBuilder();
            report.append("# 数据周报（").append(start).append(" ~ ").append(end).append("）\n\n");
            report.append("## 核心指标\n");
            for (String code : List.of("gmv", "order_cnt", "post_cnt", "pv", "dau", "feed_ctr", "ai_call_cnt")) {
                List<MetricPoint> points = overview.getOrDefault(code, List.of());
                MetricDefVO def = defs.get(code);
                String name = def == null ? code : def.name();
                String unit = def == null ? "" : def.unit();
                BigDecimal total = sum(points);
                if ("dau".equals(code) || "feed_ctr".equals(code)) {
                    BigDecimal avg = points.isEmpty()
                            ? BigDecimal.ZERO
                            : total.divide(BigDecimal.valueOf(points.size()), 2, RoundingMode.HALF_UP);
                    if ("%".equals(unit)) {
                        avg = avg.multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
                    }
                    report.append("- ").append(name).append("：日均 ").append(avg).append(unit).append("\n");
                } else {
                    report.append("- ").append(name).append("：合计 ").append(total).append(unit).append("\n");
                }
            }

            Map<String, Object> quality = dataQualityService.summary(end);
            report.append("\n## 数据质量\n");
            report.append("- 最新事件时间：").append(quality.get("latest_event_at")).append("\n");
            report.append("- 事件量：").append(quality.get("event_count")).append("\n");
            report.append("- 重复事件：").append(quality.get("duplicate_count")).append("\n");
            report.append("- ClickHouse GMV：").append(quality.get("clickhouse_gmv")).append("\n");
            report.append("- MySQL GMV：").append(quality.get("mysql_gmv")).append("\n");
            report.append("- GMV 对账差额：").append(quality.get("gmv_diff")).append("\n");
            report.append("\n## 结论\n");
            report.append("本周核心指标已汇总。GMV 对账差额为 ")
                    .append(quality.get("gmv_diff"))
                    .append(" 元，请结合数据质量与业务活动进一步判断。\n");
            return report.toString();
        } catch (Exception e) {
            log.error("生成周报失败", e);
            return "生成周报失败：" + e.getMessage();
        }
    }

    private BigDecimal sum(List<MetricPoint> points) {
        return points.stream()
                .map(MetricPoint::value)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private LocalDate parseDate(String value, LocalDate fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return LocalDate.parse(value.trim());
    }

    private String json(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    private String error(String prefix, Exception e) {
        log.warn("{}: {}", prefix, e.getMessage());
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("error", prefix + "：" + e.getMessage());
        return json(error);
    }
}
