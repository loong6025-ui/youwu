package com.example.youwu.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.youwu.common.ErrorCode;
import com.example.youwu.entity.Item;
import com.example.youwu.entity.OutboxEvent;
import com.example.youwu.entity.TradeOrder;
import com.example.youwu.exception.BizException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 100 线程抢购同一件商品。
 *
 * 断言的是【并发正确性】而不是 QPS：
 *   - 恰好 1 单成功
 *   - 其余全部是 409 状态冲突
 *   - trade_order 只有 1 条记录
 *   - 商品最终处于锁定状态
 *
 * 注意：这个测试不能加 @Transactional ——
 * 各线程需要看到彼此已提交的数据，否则抢购根本不会发生。
 */
@SpringBootTest
@ActiveProfiles("test")
class ConcurrentOrderTest extends TradeOrderTestSupport {

    private static final int THREADS = 100;

    @Autowired
    private TradeOrderService tradeOrderService;

    private Long sellerId;
    private Long buyerId;
    private Long itemId;

    @BeforeEach
    void setUp() {
        sellerId = createUser("seller");
        buyerId = createUser("buyer");
        itemId = createItem(sellerId, new BigDecimal("888.00"));
    }

    @AfterEach
    void cleanup() {
        if (itemId != null) {
            tradeOrderMapper.delete(new LambdaQueryWrapper<TradeOrder>()
                    .eq(TradeOrder::getItemId, itemId));
            itemMapper.deleteById(itemId);
        }
        if (buyerId != null) {
            outboxMapper.delete(new LambdaQueryWrapper<OutboxEvent>()
                    .eq(OutboxEvent::getPartitionKey, String.valueOf(buyerId)));
            userMapper.deleteById(buyerId);
        }
        if (sellerId != null) {
            userMapper.deleteById(sellerId);
        }
    }

    @Test
    @DisplayName("100 线程抢同一件商品：恰好 1 单成功，99 个 409")
    void 一百线程抢购() throws Exception {
        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger conflict = new AtomicInteger();
        AtomicInteger unexpected = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        for (int i = 0; i < THREADS; i++) {
            final int index = i;
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    tradeOrderService.createOrder(buyerId, itemId, "concurrent-" + index);
                    success.incrementAndGet();
                } catch (BizException e) {
                    if (e.getErrorCode() == ErrorCode.CONFLICT) {
                        conflict.incrementAndGet();
                    } else {
                        unexpected.incrementAndGet();
                    }
                } catch (Exception e) {
                    unexpected.incrementAndGet();
                }
            });
        }

        assertThat(ready.await(10, TimeUnit.SECONDS))
                .as("100 个线程应在 10 秒内全部就绪").isTrue();
        start.countDown();

        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS))
                .as("抢购线程应在 60 秒内结束").isTrue();

        assertThat(success.get()).as("只能有 1 单成功").isEqualTo(1);
        assertThat(conflict.get()).as("其余 99 个请求应返回 409").isEqualTo(99);
        assertThat(unexpected.get()).as("不应出现非 409 的异常").isZero();

        assertThat(tradeOrderMapper.selectCount(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getItemId, itemId)))
                .as("同一件商品只能有一条订单").isEqualTo(1);
        assertThat(itemMapper.selectById(itemId).getStatus())
                .as("商品应被锁定").isEqualTo(Item.STATUS_LOCKED);
    }
}
