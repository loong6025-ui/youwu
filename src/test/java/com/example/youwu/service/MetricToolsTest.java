package com.example.youwu.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MetricToolsTest {

    @Mock
    private MetricService metricService;

    @Mock
    private DataQualityService dataQualityService;

    @Mock
    private AgentTelemetry telemetry;

    private MetricTools tools;

    @BeforeEach
    void setUp() {
        tools = new MetricTools(metricService, dataQualityService, telemetry);
        when(metricService.listDefinitions()).thenReturn(List.of());
        when(metricService.query(anyString(), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());
        when(metricService.overview(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Map.of());
        when(dataQualityService.summary(any(LocalDate.class))).thenReturn(Map.of());
    }

    @Test
    @DisplayName("所有 @Tool 方法都会上报 toolCalled，供 AgentTelemetry 统计 tool_count")
    void 工具调用会被观测() {
        tools.listMetrics();
        tools.queryMetric("gmv", null, null);
        tools.compareMetric("gmv", "2026-12-01", "2026-12-01", "2026-12-02", "2026-12-02");
        tools.checkDataQuality();
        tools.draftWeeklyReport(null, null);

        verify(telemetry).toolCalled("listMetrics");
        verify(telemetry).toolCalled("queryMetric");
        verify(telemetry).toolCalled("compareMetric");
        verify(telemetry).toolCalled("checkDataQuality");
        verify(telemetry).toolCalled("draftWeeklyReport");
    }
}
