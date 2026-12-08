package com.example.youwu.service;

import com.example.youwu.vo.AgentChatResponse;
import com.example.youwu.vo.MetricDefVO;
import com.example.youwu.vo.MetricPoint;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 数据 Agent。
 *
 * 有 AI Key：走 Spring AI ChatClient + Tool Calling；
 * 没有 Key / 调用失败：走规则降级，仍然用真实指标回答，保证演示不空转。
 */
@Slf4j
@Service
@ConditionalOnProperty(name = "app.clickhouse.enabled", havingValue = "true")
public class DataAgentService {

    private static final String SYSTEM_PROMPT = """
            你是「有物」数据平台的智能数据分析助手。
            规则：
            1. 所有数字必须来自工具返回结果，绝不编造。
            2. 不允许编写或执行 SQL；只能调用 listMetrics / queryMetric / compareMetric / checkDataQuality / draftWeeklyReport。
            3. 先用一句话给结论，再列数据依据，并注明时间范围。
            4. 工具没有返回数据时，明确说“暂无数据”。
            5. 不输出手机号、邮箱等隐私信息。
            6. 周报只生成草稿，不对外发布。
            """;

    private final ChatClient chatClient;
    private final MetricTools metricTools;
    private final MetricService metricService;
    private final DataQualityService dataQualityService;
    private final AgentTelemetry telemetry;

    public DataAgentService(ObjectProvider<ChatModel> chatModelProvider,
                            MetricTools metricTools,
                            MetricService metricService,
                            DataQualityService dataQualityService,
                            AgentTelemetry telemetry) {
        ChatModel chatModel = chatModelProvider.getIfAvailable();
        this.chatClient = chatModel == null ? null : ChatClient.builder(chatModel).build();
        this.metricTools = metricTools;
        this.metricService = metricService;
        this.dataQualityService = dataQualityService;
        this.telemetry = telemetry;
        log.info("DataAgent 初始化: {}", chatClient == null ? "规则降级模式" : "Spring AI 模式");
    }

    public AgentChatResponse chat(Long userId, String question) {
        String mode = chatClient == null ? "rule-based" : "spring-ai";
        AgentTelemetry.Run run = telemetry.begin(userId, "data_agent", mode);
        try {
            if (chatClient != null) {
                try {
                    String answer = chatClient.prompt()
                            .system(SYSTEM_PROMPT)
                            .user(question)
                            .tools(metricTools)
                            .call()
                            .content();
                    if (answer != null && !answer.isBlank()) {
                        run.success("spring-ai");
                        return new AgentChatResponse(answer, "spring-ai");
                    }
                    mode = "rule-based";
                } catch (Exception e) {
                    mode = "rule-based";
                    log.warn("Spring AI 调用失败，降级规则模式", e);
                }
            }

            String answer = fallback(question);
            run.success(mode);
            return new AgentChatResponse(answer, mode);
        } catch (Exception e) {
            run.failure(mode, e);
            throw e;
        }
    }

    public String weeklyReport(LocalDate start, LocalDate end) {
        return metricTools.weeklyReport(start, end);
    }

    private String fallback(String question) {
        String q = question == null ? "" : question.toLowerCase(Locale.ROOT);
        if (q.contains("周报") || q.contains("report") || q.contains("weekly")) {
            return metricTools.weeklyReport(LocalDate.now().minusDays(6), LocalDate.now());
        }
        if (q.contains("质量") || q.contains("对账") || q.contains("quality") || q.contains("dq")) {
            return qualityText();
        }
        if ((q.contains("指标") || q.contains("metric"))
                && (q.contains("哪些") || q.contains("列表") || q.contains("有什么")
                || q.contains("list") || q.contains("available"))) {
            return metricListText();
        }
        if (q.contains("gmv") || q.contains("成交") || q.contains("销售额")) {
            return metricText("gmv");
        }
        if (q.contains("dau") || q.contains("日活")) {
            return metricText("dau");
        }
        if (q.contains("订单")) {
            return metricText("order_cnt");
        }
        if (q.contains("发帖")) {
            return metricText("post_cnt");
        }
        if (q.contains("点击率") || q.contains("ctr")) {
            return metricText("feed_ctr");
        }
        return metricListText()
                + "\n\n你可以问：最近 7 天 GMV、DAU、订单数、数据质量，或“生成周报”。"
                + "\n当前为规则模式（未配置 AI Key），配置 AI_CHAT_MODEL=openai 与 AI_API_KEY 后会切换到大模型。";
    }

    private String metricText(String code) {
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(6);
        List<MetricPoint> points = metricService.query(code, start, end);
        BigDecimal total = points.stream()
                .map(MetricPoint::value)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        MetricDefVO def = metricService.listDefinitions().stream()
                .filter(d -> d.code().equals(code))
                .findFirst()
                .orElse(null);
        String name = def == null ? code : def.name();
        String unit = def == null ? "" : def.unit();

        StringBuilder sb = new StringBuilder();
        sb.append("最近 7 天 ").append(name).append("合计：").append(total).append(unit).append("。\n");
        for (MetricPoint point : points) {
            sb.append("- ").append(point.dt()).append("：").append(point.value()).append(unit).append("\n");
        }
        return sb.toString();
    }

    private String qualityText() {
        Map<String, Object> quality = dataQualityService.summary(LocalDate.now());
        return "数据质量摘要：\n"
                + "- 最新事件时间：" + quality.get("latest_event_at") + "\n"
                + "- 事件量：" + quality.get("event_count") + "\n"
                + "- 重复事件：" + quality.get("duplicate_count") + "\n"
                + "- ClickHouse GMV：" + quality.get("clickhouse_gmv") + "\n"
                + "- MySQL GMV：" + quality.get("mysql_gmv") + "\n"
                + "- GMV 对账差额：" + quality.get("gmv_diff");
    }

    private String metricListText() {
        return "可用指标：\n" + metricService.listDefinitions().stream()
                .map(d -> "- " + d.code() + "：" + d.name() + "（" + d.unit() + "）")
                .collect(Collectors.joining("\n"));
    }
}
