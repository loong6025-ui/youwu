package com.example.youwu.service;

import com.example.youwu.data.ClickHouseClient;
import com.example.youwu.data.metric.MetricCache;
import com.example.youwu.entity.MetricDef;
import com.example.youwu.mapper.MetricDefMapper;
import com.example.youwu.vo.MetricPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MetricServiceTest {

    @Mock
    private MetricDefMapper metricDefMapper;

    @Mock
    private ClickHouseClient clickHouseClient;

    @Mock
    private MetricCache metricCache;

    private MetricService metricService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        metricService = new MetricService(metricDefMapper, clickHouseClient, metricCache);
        lenient().when(metricCache.getOrLoad(anyString(), any(Duration.class), any(Supplier.class)))
                .thenAnswer(invocation -> ((Supplier<List<MetricPoint>>) invocation.getArgument(2)).get());
    }

    @Test
    @DisplayName("按 metric_def 模板查询 ClickHouse，并映射为时间序列")
    @SuppressWarnings("unchecked")
    void 按模板查询() {
        MetricDef def = new MetricDef();
        def.setCode("gmv");
        def.setName("成交额");
        def.setSqlTemplate("SELECT ... :start ... :end");
        def.setVersion(1);
        def.setStatus(1);
        when(metricDefMapper.selectList(any())).thenReturn(List.of(def));
        metricService.reloadDefinitions();

        when(clickHouseClient.queryForList(eq(def.getSqlTemplate()), anyMap()))
                .thenReturn(List.of(Map.<String, Object>of("dt", "2026-12-03", "value", 100)));

        List<MetricPoint> points = metricService.query(
                "gmv", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3));

        assertThat(points).hasSize(1);
        assertThat(points.get(0).dt()).isEqualTo("2026-12-03");
        assertThat(points.get(0).value()).isEqualByComparingTo("100");
        verify(clickHouseClient).queryForList(eq(def.getSqlTemplate()), anyMap());
    }

    @Test
    @DisplayName("未知指标返回 404")
    void 未知指标() {
        when(metricDefMapper.selectList(any())).thenReturn(List.of());
        metricService.reloadDefinitions();

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        metricService.query("nope", LocalDate.now().minusDays(1), LocalDate.now()))
                .isInstanceOf(com.example.youwu.exception.BizException.class);
    }
}
