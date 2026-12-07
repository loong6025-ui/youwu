package com.example.youwu.data.metric;

import com.example.youwu.vo.MetricPoint;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

/**
 * 指标查询的 Redis 缓存。
 *
 * 策略：cache-aside + 短 TTL + SETNX 防击穿。
 *   · 命中：直接返回，避免重复扫 ClickHouse
 *   · 未命中：抢 SETNX 锁，只有一个人回源；其他人短暂等待缓存
 *   · Redis 不可用：降级直查 ClickHouse，不能让看板整体挂掉
 *
 * TTL 默认 60 秒：指标是分钟级更新，不需要强实时；
 * 缓存键带指标版本，口径升级后旧缓存自然失效。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MetricCache {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Duration LOCK_TTL = Duration.ofSeconds(5);

    private final StringRedisTemplate redis;

    public List<MetricPoint> getOrLoad(String key, Duration ttl, Supplier<List<MetricPoint>> loader) {
        List<MetricPoint> cached = read(key);
        if (cached != null) {
            return cached;
        }

        boolean locked;
        try {
            locked = Boolean.TRUE.equals(
                    redis.opsForValue().setIfAbsent(key + ":lock", "1", LOCK_TTL));
        } catch (Exception e) {
            log.warn("Redis 不可用，指标查询降级为直查 ClickHouse key={}", key, e);
            return loader.get();
        }

        if (locked) {
            try {
                List<MetricPoint> points = loader.get();
                write(key, points, ttl);
                return points;
            } finally {
                try {
                    redis.delete(key + ":lock");
                } catch (Exception e) {
                    log.warn("释放指标缓存锁失败 key={}", key, e);
                }
            }
        }

        // 其他请求正在回源：短暂等待，避免并发打爆 ClickHouse
        for (int i = 0; i < 3; i++) {
            try {
                Thread.sleep(30);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            cached = read(key);
            if (cached != null) {
                return cached;
            }
        }
        return loader.get();
    }

    private List<MetricPoint> read(String key) {
        try {
            String json = redis.opsForValue().get(key);
            if (json == null) {
                return null;
            }
            return MAPPER.readValue(json, new TypeReference<List<MetricPoint>>() {
            });
        } catch (Exception e) {
            log.warn("读取指标缓存失败，按未命中处理 key={}", key, e);
            return null;
        }
    }

    private void write(String key, List<MetricPoint> points, Duration ttl) {
        try {
            redis.opsForValue().set(key, MAPPER.writeValueAsString(points), ttl);
        } catch (Exception e) {
            log.warn("写入指标缓存失败 key={}", key, e);
        }
    }
}
