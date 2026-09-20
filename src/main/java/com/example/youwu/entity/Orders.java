package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单（临时模型）。
 *
 * ⚠️ M3 会被 {@code trade_order} 整体替换：
 *    届时会有 buyerId / sellerId / itemId，且订单状态与资金状态拆成两个独立字段
 *    （纠纷期间订单停在"已签收"但资金必须锁定，单一状态字段表达不了这个中间态）。
 */
@Data
@TableName("orders")
public class Orders {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String orderNo;

    private String productName;

    /** 金额一律 BigDecimal。绝不用 double —— 浮点误差会直接在钱上出错 */
    private BigDecimal amount;

    /** 0 待支付 1 已支付 2 已完成 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime payTime;
}
