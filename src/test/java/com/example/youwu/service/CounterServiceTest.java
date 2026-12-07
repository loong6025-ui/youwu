package com.example.youwu.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CounterServiceTest {

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private com.example.youwu.mapper.PostMapper postMapper;

    private CounterService counterService;

    @BeforeEach
    void setUp() {
        lenient().when(redis.opsForValue()).thenReturn(valueOperations);
        counterService = new CounterService(redis, postMapper);
    }

    @Test
    @DisplayName("浏览计数写 Redis INCR")
    void 浏览计数() {
        when(valueOperations.increment("post:view:1")).thenReturn(5L);

        assertThat(counterService.incrementView(1L)).isEqualTo(5L);
    }

    @Test
    @DisplayName("Redis 失败时计数降级忽略，不影响主流程")
    void Redis失败降级() {
        when(valueOperations.increment("post:like:1"))
                .thenThrow(new RedisConnectionFailureException("down"));

        assertThat(counterService.incrementLike(1L)).isNull();
    }

    @Test
    @DisplayName("flush 用 SCAN + GETDEL 把增量写回 MySQL")
    @SuppressWarnings("unchecked")
    void 计数落库() throws Exception {
        Cursor<String> viewCursor = mock(Cursor.class);
        Cursor<String> emptyCursor = mock(Cursor.class);
        Cursor<String> emptyCursor2 = mock(Cursor.class);
        when(redis.scan(any(ScanOptions.class)))
                .thenReturn(viewCursor, emptyCursor, emptyCursor2);
        when(viewCursor.hasNext()).thenReturn(true, false);
        when(viewCursor.next()).thenReturn("post:view:1");
        when(emptyCursor.hasNext()).thenReturn(false);
        when(emptyCursor2.hasNext()).thenReturn(false);
        when(valueOperations.getAndDelete("post:view:1")).thenReturn("5");
        when(postMapper.incrementCounts(1L, 5, 0, 0)).thenReturn(1);

        counterService.flush();

        verify(postMapper).incrementCounts(1L, 5, 0, 0);
        verify(viewCursor).close();
    }
}
