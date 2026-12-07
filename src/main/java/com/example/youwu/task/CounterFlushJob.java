package com.example.youwu.task;

import com.example.youwu.service.CounterService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 计数落库任务。测试环境通过 app.counter.flush-enabled=false 关闭。
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.counter.flush-enabled", havingValue = "true", matchIfMissing = true)
public class CounterFlushJob {

    private final CounterService counterService;

    @Scheduled(fixedDelayString = "${app.counter.flush-interval-ms:60000}")
    public void flush() {
        counterService.flush();
    }
}
