package com.example.youwu.service;

import com.example.youwu.vo.AgentChatResponse;
import com.example.youwu.vo.MetricDefVO;
import com.example.youwu.vo.MetricPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

/**
 * 数据 Agent 的规则模式评估集。
 *
 * 这是“无 Key”分支的回归：20 个固定问题，断言每个问题都落到预期指标/工具，
 * 不依赖真实模型，因此可以进 CI。
 *
 * 有 Key 的真实模型评估用 scripts/smoke/agent-eval.ps1 手动跑；
 * 这里只验证确定性降级路径，避免模型波动导致测试不稳定。
 */
@ExtendWith(MockitoExtension.class)
class DataAgentEvalTest {

    private static final List<MetricDefVO> DEFINITIONS = List.of(
            def("gmv", "成交额", "元"),
            def("dau", "日活跃用户数", "人"),
            def("order_cnt", "支付订单数", "单"),
            def("post_cnt", "发帖数", "条"),
            def("feed_ctr", "信息流点击率", "%"),
            def("pv", "浏览量", "次"),
            def("ai_call_cnt", "AI 调用次数", "次")
    );

    @Mock
    private ObjectProvider<ChatModel> chatModelProvider;

    @Mock
    private MetricTools metricTools;

    @Mock
    private MetricService metricService;

    @Mock
    private DataQualityService dataQualityService;

    @Mock
    private TrackService trackService;

    private DataAgentService agent;

    @BeforeEach
    void setUp() {
        lenient().when(chatModelProvider.getIfAvailable()).thenReturn(null);
        lenient().when(metricService.listDefinitions()).thenReturn(DEFINITIONS);
        lenient().when(metricService.query(anyString(), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(new MetricPoint("2026-12-07", new BigDecimal("123.45"))));
        lenient().when(dataQualityService.summary(any(LocalDate.class))).thenReturn(Map.of(
                "latest_event_at", "2026-12-07 10:00:00",
                "event_count", 1000,
                "duplicate_count", 0,
                "clickhouse_gmv", new BigDecimal("123.45"),
                "mysql_gmv", new BigDecimal("123.45"),
                "gmv_diff", BigDecimal.ZERO));
        lenient().when(metricTools.weeklyReport(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn("weekly-report");

        agent = new DataAgentService(
                chatModelProvider, metricTools, metricService, dataQualityService,
                new AgentTelemetry(trackService, Runnable::run));
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("cases")
    @DisplayName("规则模式：20 个固定问题都落到预期指标/工具")
    void 规则模式评估集(String question, String expected) {
        AgentChatResponse response = agent.chat(1L, question);

        assertThat(response.mode()).isEqualTo("rule-based");
        assertThat(response.answer()).isNotBlank().contains(expected);
    }

    static Stream<Arguments> cases() {
        return Stream.of(
                Arguments.of("最近七天 GMV 怎么样", "成交额"),
                Arguments.of("gmv 是多少", "成交额"),
                Arguments.of("成交额最近怎么样", "成交额"),
                Arguments.of("销售额怎么样", "成交额"),
                Arguments.of("最近 DAU", "日活跃用户数"),
                Arguments.of("日活多少", "日活跃用户数"),
                Arguments.of("订单数", "支付订单数"),
                Arguments.of("最近订单怎么样", "支付订单数"),
                Arguments.of("发帖数", "发帖数"),
                Arguments.of("最近发帖量", "发帖数"),
                Arguments.of("点击率", "信息流点击率"),
                Arguments.of("CTR 怎么样", "信息流点击率"),
                Arguments.of("数据质量", "GMV 对账差额"),
                Arguments.of("质量有没有问题", "GMV 对账差额"),
                Arguments.of("dq 怎么样", "GMV 对账差额"),
                Arguments.of("对账差额", "GMV 对账差额"),
                Arguments.of("帮我生成周报", "weekly-report"),
                Arguments.of("weekly report", "weekly-report"),
                Arguments.of("有哪些指标", "可用指标"),
                Arguments.of("今天天气", "你可以问")
        );
    }

    private static MetricDefVO def(String code, String name, String unit) {
        return new MetricDefVO(code, name, code + " 描述", code + " 口径", unit, "day", 2);
    }
}
