package com.example.youwu.service;

import com.example.youwu.dto.TrackEventRequest;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Agent 调用观测。
 *
 * 只发“可丢”的 ai_chat_started / ai_chat_finished 遥测事件：
 *   · 不阻塞对话主流程
 *   · Kafka 不可用时由 TrackService 吞掉异常
 *   · 不记录原始问题，只记录场景、模式、延迟、工具次数和成败
 *
 * 同步调用（数据 Agent / 物灵普通对话）用 {@link #begin}，工具方法可以
 * 通过 {@link #toolCalled(String)} 计数；SSE 流式调用用
 * {@link #beginStreaming}，不绑定 ThreadLocal —— 否则 Tomcat 线程复用会
 * 把未清理的 Run 带到下一个请求里。
 */
@Slf4j
@Component
public class AgentTelemetry {

    private static final ThreadLocal<Run> CURRENT = new ThreadLocal<>();

    /**
     * 单线程 + 有界队列：保证 started 先于 finished，同时埋点洪峰时丢弃而不是
     * 无限堆积。Kafka 发送会同步等 ack（最多 3 秒），所以绝不能放在请求线程里。
     */
    private static final Executor ASYNC = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1024),
            runnable -> {
                Thread thread = new Thread(runnable, "agent-telemetry");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.DiscardPolicy());

    private final TrackService trackService;
    private final Executor executor;

    @Autowired
    public AgentTelemetry(TrackService trackService) {
        this(trackService, ASYNC);
    }

    /** 测试可传 Runnable::run，避免异步断言 */
    AgentTelemetry(TrackService trackService, Executor executor) {
        this.trackService = trackService;
        this.executor = executor;
    }

    /** 同步调用：绑定当前线程，工具调用可以自动计数 */
    public Run begin(Long userId, String scene, String plannedMode) {
        Run run = create(userId, scene, plannedMode);
        CURRENT.set(run);
        emitStarted(run);
        return run;
    }

    /**
     * 流式调用：不绑定 ThreadLocal，工具调用可能发生在 Reactor 线程。
     * 因此流式场景的 tool_count 记为 0；同步 Agent/物灵对话才统计工具次数。
     */
    public Run beginStreaming(Long userId, String scene, String plannedMode) {
        Run run = create(userId, scene, plannedMode);
        emitStarted(run);
        return run;
    }

    /** 由 @Tool 方法调用；没有活跃 Run 时是 no-op */
    public void toolCalled(String toolName) {
        Run run = CURRENT.get();
        if (run != null) {
            run.toolCalled(toolName);
        }
    }

    private Run create(Long userId, String scene, String plannedMode) {
        String traceId = MDC.get("traceId");
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString();
        }
        return new Run(userId, scene, plannedMode, traceId);
    }

    private void emitStarted(Run run) {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("scene", run.scene);
        props.put("mode", run.plannedMode);
        emit("ai_chat_started", run, props);
    }

    private void emitFinished(Run run, String mode, boolean success, Throwable error) {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("scene", run.scene);
        props.put("mode", mode);
        props.put("latency_ms", run.latencyMs());
        props.put("tool_count", run.toolCount.get());
        props.put("tools", String.join(",", run.tools));
        props.put("success", success);
        if (!success && error != null) {
            props.put("error_type", error.getClass().getSimpleName());
        }
        emit("ai_chat_finished", run, props);
    }

    private void emit(String eventType, Run run, Map<String, Object> props) {
        try {
            TrackEventRequest request = new TrackEventRequest();
            request.setEventType(eventType);
            request.setSessionId("agent");
            request.setEntityType("agent");
            request.setEntityId(run.userId);
            request.setTraceId(run.traceId);
            request.setProps(props);
            executor.execute(() -> {
                try {
                    trackService.track(run.userId, List.of(request));
                } catch (Exception e) {
                    // 观测失败不能影响对话
                    log.warn("Agent 埋点发送失败 eventType={} scene={} userId={}",
                            eventType, run.scene, run.userId, e);
                }
            });
        } catch (Exception e) {
            log.warn("Agent 埋点任务提交失败 eventType={} scene={} userId={}",
                    eventType, run.scene, run.userId, e);
        }
    }

    public final class Run {

        private final Long userId;
        private final String scene;
        private final String plannedMode;
        private final String traceId;
        private final long startedAt = System.nanoTime();
        private final AtomicBoolean finished = new AtomicBoolean(false);
        private final AtomicInteger toolCount = new AtomicInteger();
        private final List<String> tools = new CopyOnWriteArrayList<>();

        private Run(Long userId, String scene, String plannedMode, String traceId) {
            this.userId = userId;
            this.scene = scene;
            this.plannedMode = plannedMode;
            this.traceId = traceId;
        }

        public void toolCalled(String toolName) {
            if (toolName != null && !toolName.isBlank()) {
                toolCount.incrementAndGet();
                tools.add(toolName);
            }
        }

        public void success(String mode) {
            finish(mode, true, null);
        }

        public void failure(String mode, Throwable error) {
            finish(mode, false, error);
        }

        public String traceId() {
            return traceId;
        }

        private void finish(String mode, boolean success, Throwable error) {
            if (!finished.compareAndSet(false, true)) {
                return;
            }
            if (CURRENT.get() == this) {
                CURRENT.remove();
            }
            emitFinished(this, mode, success, error);
        }

        private long latencyMs() {
            return (System.nanoTime() - startedAt) / 1_000_000;
        }
    }
}
