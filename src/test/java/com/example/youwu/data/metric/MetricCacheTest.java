package com.example.youwu.data.metric;

import com.example.youwu.vo.MetricPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MetricCacheTest {

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private MetricCache cache;

    @BeforeEach
    void setUp() {
        lenient().when(redis.opsForValue()).thenReturn(valueOperations);
        cache = new MetricCache(redis);
    }

    @Test
    @DisplayName("缓存命中时不调用 loader")
    void 命中缓存() {
        when(valueOperations.get("k"))
                .thenReturn("[{\"dt\":\"2026-12-03\",\"value\":100.00}]");
        AtomicBoolean loaded = new AtomicBoolean(false);

        List<MetricPoint> points = cache.getOrLoad("k", Duration.ofSeconds(60), () -> {
            loaded.set(true);
            return List.of();
        });

        assertThat(points).hasSize(1);
        assertThat(points.get(0).value()).isEqualByComparingTo("100.00");
        assertThat(loaded).isFalse();
    }

    @Test
    @DisplayName("未命中时抢锁回源并写缓存")
    void 未命中回源() {
        when(valueOperations.get("k2")).thenReturn(null);
        when(valueOperations.setIfAbsent(eq("k2:lock"), eq("1"), any(Duration.class)))
                .thenReturn(true);
        List<MetricPoint> expected = List.of(
                new MetricPoint("2026-12-03", new BigDecimal("1.23")));

        List<MetricPoint> points = cache.getOrLoad("k2", Duration.ofSeconds(60), () -> expected);

        assertThat(points).isEqualTo(expected);
        verify(valueOperations).set(eq("k2"), anyString(), eq(Duration.ofSeconds(60)));
        verify(redis).delete("k2:lock");
    }

    @Test
    @DisplayName("Redis 不可用时降级直查 loader")
    void Redis不可用时降级() {
        when(valueOperations.get("k3")).thenThrow(new RedisConnectionFailureException("down"));
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenThrow(new RedisConnectionFailureException("down"));
        List<MetricPoint> expected = List.of(
                new MetricPoint("2026-12-03", BigDecimal.TEN));

        List<MetricPoint> points = cache.getOrLoad("k3", Duration.ofSeconds(60), () -> expected);

        assertThat(points).isEqualTo(expected);
    }
}
