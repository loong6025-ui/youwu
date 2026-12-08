package com.example.youwu.service;

import com.example.youwu.dto.TrackEventRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AgentTelemetryTest {

    @Mock
    private TrackService trackService;

    private AgentTelemetry telemetry;

    @BeforeEach
    void setUp() {
        // 直接执行，避免测试里等待异步线程
        telemetry = new AgentTelemetry(trackService, Runnable::run);
    }

    @Test
    @DisplayName("同步调用：开始/结束事件带 mode、延迟、工具次数和成败")
    @SuppressWarnings("unchecked")
    void 同步调用记录观测事件() {
        AgentTelemetry.Run run = telemetry.begin(1L, "data_agent", "spring-ai");
        telemetry.toolCalled("queryMetric");
        telemetry.toolCalled("checkDataQuality");
        run.success("spring-ai");

        ArgumentCaptor<List<TrackEventRequest>> captor = ArgumentCaptor.forClass(List.class);
        verify(trackService, times(2)).track(eq(1L), captor.capture());

        List<TrackEventRequest> events = captor.getAllValues().stream()
                .flatMap(List::stream)
                .toList();
        assertThat(events).extracting(TrackEventRequest::getEventType)
                .containsExactly("ai_chat_started", "ai_chat_finished");

        Map<String, Object> finished = events.get(1).getProps();
        assertThat(finished)
                .containsEntry("scene", "data_agent")
                .containsEntry("mode", "spring-ai")
                .containsEntry("tool_count", 2)
                .containsEntry("tools", "queryMetric,checkDataQuality")
                .containsEntry("success", true);
        assertThat(finished.get("latency_ms")).isInstanceOf(Long.class);
    }

    @Test
    @DisplayName("失败调用：记录 success=false 与异常类型，不记录异常消息")
    @SuppressWarnings("unchecked")
    void 失败调用记录异常类型() {
        AgentTelemetry.Run run = telemetry.begin(2L, "pet", "spring-ai");
        run.failure("rule-based", new IllegalStateException("prompt contains user text"));

        ArgumentCaptor<List<TrackEventRequest>> captor = ArgumentCaptor.forClass(List.class);
        verify(trackService, times(2)).track(eq(2L), captor.capture());

        Map<String, Object> finished = captor.getAllValues().get(1).get(0).getProps();
        assertThat(finished)
                .containsEntry("scene", "pet")
                .containsEntry("mode", "rule-based")
                .containsEntry("success", false)
                .containsEntry("error_type", "IllegalStateException")
                .doesNotContainKey("error");
    }

    @Test
    @DisplayName("Run 只结束一次；流式调用不绑定 ThreadLocal，工具计数为 0")
    @SuppressWarnings("unchecked")
    void 流式调用不绑定线程且只结束一次() {
        AgentTelemetry.Run run = telemetry.beginStreaming(3L, "pet", "spring-ai");
        telemetry.toolCalled("searchPosts"); // 没有 ThreadLocal 绑定，不应计数
        run.success("spring-ai");
        run.failure("spring-ai", new RuntimeException("second finish"));

        ArgumentCaptor<List<TrackEventRequest>> captor = ArgumentCaptor.forClass(List.class);
        verify(trackService, times(2)).track(eq(3L), captor.capture());

        Map<String, Object> finished = captor.getAllValues().get(1).get(0).getProps();
        assertThat(finished)
                .containsEntry("success", true)
                .containsEntry("tool_count", 0);
    }

    @Test
    @DisplayName("埋点失败不影响主流程")
    void 埋点失败被吞掉() {
        org.mockito.Mockito.doThrow(new IllegalStateException("kafka down"))
                .when(trackService).track(any(), anyList());

        AgentTelemetry.Run run = telemetry.begin(4L, "data_agent", "rule-based");
        run.success("rule-based");

        assertThat(run.traceId()).isNotBlank();
    }
}
