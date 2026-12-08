package com.example.youwu.service;

import com.example.youwu.vo.AgentChatResponse;
import com.example.youwu.vo.MetricDefVO;
import com.example.youwu.vo.MetricPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataAgentServiceTest {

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

    private DataAgentService agentService;

    @BeforeEach
    void setUp() {
        when(chatModelProvider.getIfAvailable()).thenReturn(null);
        agentService = new DataAgentService(
                chatModelProvider, metricTools, metricService, dataQualityService,
                new AgentTelemetry(trackService, Runnable::run));
    }

    @Test
    @DisplayName("无 AI Key 时规则降级：生成周报")
    void 无Key生成周报() {
        when(metricTools.weeklyReport(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn("weekly-report");

        AgentChatResponse response = agentService.chat(1L, "帮我生成周报");

        assertThat(response.answer()).isEqualTo("weekly-report");
        assertThat(response.mode()).isEqualTo("rule-based");
    }

    @Test
    @DisplayName("无 AI Key 时规则降级：GMV 查询仍返回真实指标")
    void 无Key查询GMV() {
        when(metricService.query(eq("gmv"), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(new MetricPoint("2026-12-03", new BigDecimal("100"))));
        when(metricService.listDefinitions()).thenReturn(List.of(
                new MetricDefVO("gmv", "成交额", "desc", "def", "元", "day", 1)));

        AgentChatResponse response = agentService.chat(1L, "最近 GMV 怎么样");

        assertThat(response.answer()).contains("100");
        assertThat(response.mode()).isEqualTo("rule-based");
    }

    @Test
    @DisplayName("无 AI Key 时规则降级：数据质量摘要")
    void 无Key数据质量() {
        when(dataQualityService.summary(any(LocalDate.class))).thenReturn(Map.of(
                "latest_event_at", "2026-12-03 20:00:00",
                "event_count", 1000,
                "duplicate_count", 0,
                "clickhouse_gmv", new BigDecimal("10.00"),
                "mysql_gmv", new BigDecimal("10.00"),
                "gmv_diff", BigDecimal.ZERO));

        AgentChatResponse response = agentService.chat(1L, "数据质量怎么样");

        assertThat(response.answer()).contains("事件量", "GMV 对账差额");
        assertThat(response.mode()).isEqualTo("rule-based");
    }
}
