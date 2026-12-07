package com.example.youwu.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.youwu.entity.OutboxEvent;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface OutboxMapper extends BaseMapper<OutboxEvent> {

    /**
     * 取一批待发送事件。
     *
     * FOR UPDATE SKIP LOCKED：多实例发布器不会抢同一批行；
     * 单机演示也能避免同一进程的两个调度线程重复处理。
     */
    @Select("""
            SELECT *
            FROM outbox
            WHERE status = 0
              AND next_retry_at <= NOW()
            ORDER BY id
            LIMIT #{limit}
            FOR UPDATE SKIP LOCKED
            """)
    List<OutboxEvent> selectPending(@Param("limit") int limit);

    @Update("""
            UPDATE outbox
            SET status = 1, sent_at = NOW()
            WHERE id = #{id}
            """)
    int markSent(@Param("id") Long id);

    /**
     * 失败重试：增加次数、设置退避时间；达到上限置为 2（死信，人工处理）。
     * MySQL 的 IF 在更新前读取 retry_count，retry_count + 1 即本次重试后的值。
     */
    @Update("""
            UPDATE outbox
            SET retry_count = retry_count + 1,
                next_retry_at = DATE_ADD(NOW(), INTERVAL #{delaySeconds} SECOND),
                status = IF(retry_count + 1 >= #{maxRetry}, 2, 0)
            WHERE id = #{id}
            """)
    int markRetry(@Param("id") Long id,
                  @Param("delaySeconds") int delaySeconds,
                  @Param("maxRetry") int maxRetry);
}
