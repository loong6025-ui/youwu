package com.example.youwu.vo;

import com.example.youwu.entity.MetricDef;

/**
 * 指标字典出参。
 */
public record MetricDefVO(
        String code,
        String name,
        String description,
        String definition,
        String unit,
        String grain,
        Integer version
) {

    public static MetricDefVO from(MetricDef def) {
        return new MetricDefVO(
                def.getCode(),
                def.getName(),
                def.getDescription(),
                def.getDefinition(),
                def.getUnit(),
                def.getGrain(),
                def.getVersion()
        );
    }
}
