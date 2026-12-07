package com.example.youwu.service;

import com.example.youwu.data.ClickHouseClient;
import com.example.youwu.entity.DqResult;
import com.example.youwu.entity.DqRule;
import com.example.youwu.mapper.DqResultMapper;
import com.example.youwu.mapper.DqRuleMapper;
import com.example.youwu.mapper.TradeOrderMapper;
import com.example.youwu.vo.DqResultVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataQualityServiceTest {

    @Mock
    private ClickHouseClient clickHouseClient;

    @Mock
    private TradeOrderMapper tradeOrderMapper;

    @Mock
    private DqRuleMapper dqRuleMapper;

    @Mock
    private DqResultMapper dqResultMapper;

    private DataQualityService dataQualityService;

    @BeforeEach
    void setUp() {
        dataQualityService = new DataQualityService(
                clickHouseClient, tradeOrderMapper, dqRuleMapper, dqResultMapper);
    }

    @Test
    @DisplayName("新鲜度规则：最新事件在阈值内应 PASS")
    void 新鲜度PASS() {
        DqRule rule = new DqRule();
        rule.setCode("events_freshness");
        rule.setRuleType("freshness");
        rule.setConfig("{\"maxAgeSeconds\":600}");
        when(dqRuleMapper.selectList(any())).thenReturn(List.of(rule));
        when(clickHouseClient.queryForList(anyString()))
                .thenReturn(List.of(Map.of("latest", LocalDateTime.now().minusSeconds(10))));
        when(dqResultMapper.insert(org.mockito.ArgumentMatchers.<DqResult>any())).thenReturn(1);

        List<DqResultVO> results = dataQualityService.run(LocalDate.now());

        assertThat(results).hasSize(1);
        assertThat(results.get(0).status()).isEqualTo("PASS");
        verify(dqResultMapper).insert(org.mockito.ArgumentMatchers.<DqResult>any());
    }
}
