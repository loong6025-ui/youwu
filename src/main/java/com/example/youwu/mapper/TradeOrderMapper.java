package com.example.youwu.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.youwu.entity.TradeOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface TradeOrderMapper extends BaseMapper<TradeOrder> {

    /**
     * 已支付订单金额，用于和 ClickHouse GMV 对账。
     * 20/30/40/50 都算已付款；90 及以后是取消/退款，不计入。
     */
    @Select("""
            SELECT COALESCE(SUM(amount), 0)
            FROM trade_order
            WHERE order_status >= 20
              AND order_status < 90
              AND pay_time >= #{from}
              AND pay_time < #{to}
            """)
    BigDecimal sumPaidAmount(@Param("from") LocalDateTime from,
                             @Param("to") LocalDateTime to);
}
