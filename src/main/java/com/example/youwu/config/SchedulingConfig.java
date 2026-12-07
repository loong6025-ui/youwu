package com.example.youwu.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 开启定时任务：Outbox 发布器、Redis 计数落库、订单超时扫描都依赖它。
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
