package com.example.youwu.vo;

import java.math.BigDecimal;

/**
 * 指标时间序列点。
 */
public record MetricPoint(String dt, BigDecimal value) {
}
