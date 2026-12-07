package com.example.youwu.data.metric;

import com.example.youwu.entity.MetricDef;
import com.example.youwu.mapper.MetricDefMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 指标模板安全约束：
 *   · 只能查 metrics_1m
 *   · 只允许单条 SELECT
 *   · 必须用 :start / :end 参数，不能拼接用户输入
 */
@SpringBootTest
@ActiveProfiles("test")
class MetricDefSecurityTest {

    @Autowired
    private MetricDefMapper metricDefMapper;

    @Test
    @DisplayName("所有指标模板都是只读、单语句、参数化")
    void 指标模板只读且参数化() {
        List<MetricDef> definitions = metricDefMapper.selectList(null);
        assertThat(definitions).isNotEmpty();

        for (MetricDef def : definitions) {
            String sql = def.getSqlTemplate().toLowerCase(Locale.ROOT);
            assertThat(sql).as(def.getCode())
                    .contains(":start", ":end", "metrics_1m")
                    .doesNotContain(";", "insert ", "update ", "delete ", "drop ",
                            "alter ", "truncate ", "union ");
        }
    }
}
