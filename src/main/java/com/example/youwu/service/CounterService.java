package com.example.youwu.service;

import com.example.youwu.mapper.PostMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * 浏览/点赞计数。
 *
 * 写路径只打 Redis，不更新 MySQL 热点行；
 * 定时任务用 SCAN + GETDEL 取增量，再批量落库。
 *
 * 取舍：GETDEL 之后、UPDATE 之前进程崩溃会丢一个窗口的计数；
 * 展示型计数可接受。金额类数据绝不走这条路径。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CounterService {

    private static final String VIEW_PREFIX = "post:view:";
    private static final String LIKE_PREFIX = "post:like:";
    private static final String COLLECT_PREFIX = "post:collect:";

    private final StringRedisTemplate redis;
    private final PostMapper postMapper;

    public Long incrementView(Long postId) {
        return increment(VIEW_PREFIX + postId, "浏览", postId);
    }

    public Long incrementLike(Long postId) {
        return increment(LIKE_PREFIX + postId, "点赞", postId);
    }

    private Long increment(String key, String type, Long postId) {
        try {
            return redis.opsForValue().increment(key);
        } catch (Exception e) {
            // 计数是旁路能力：Redis 挂了不能影响帖子浏览/点赞的主流程
            log.warn("Redis {} 计数失败，降级忽略 postId={}", type, postId, e);
            return null;
        }
    }

    public void flush() {
        flushPrefix(VIEW_PREFIX, "view");
        flushPrefix(LIKE_PREFIX, "like");
        flushPrefix(COLLECT_PREFIX, "collect");
    }

    private void flushPrefix(String prefix, String type) {
        try (Cursor<String> cursor = redis.scan(
                ScanOptions.scanOptions().match(prefix + "*").count(500).build())) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                try {
                    String deltaStr = redis.opsForValue().getAndDelete(key);
                    if (deltaStr == null) {
                        continue;
                    }
                    long delta = Long.parseLong(deltaStr);
                    if (delta == 0) {
                        continue;
                    }
                    Long postId = Long.valueOf(key.substring(prefix.length()));
                    int updated = postMapper.incrementCounts(
                            postId,
                            "view".equals(type) ? delta : 0,
                            "like".equals(type) ? delta : 0,
                            "collect".equals(type) ? delta : 0);
                    if (updated == 0) {
                        log.warn("计数落库目标帖子不存在 key={} delta={}", key, delta);
                    }
                } catch (Exception e) {
                    log.warn("计数落库失败 key={}", key, e);
                }
            }
        } catch (Exception e) {
            log.warn("Redis SCAN 失败 prefix={}", prefix, e);
        }
    }
}
