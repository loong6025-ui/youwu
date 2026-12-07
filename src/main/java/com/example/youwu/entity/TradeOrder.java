package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 交易订单。
 *
 * ★ 订单状态与资金状态是两个独立字段：
 *   纠纷期间订单可能停在"已签收"，但资金必须仍在托管中 ——
 *   单一状态字段表达不了这个中间态。
 *
 * 所有状态变更都走 UPDATE ... WHERE order_status = 期望值，
 * 靠影响行数判断是否成功，禁止"先查后改"。
 */
@Data
@TableName("trade_order")
public class TradeOrder {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private Long itemId;

    private Long buyerId;

    private Long sellerId;

    /** 成交金额，BigDecimal + DECIMAL(10,2)，绝不用 double */
    private BigDecimal amount;

    /** 10待付款 20已付款 30已发货 40已签收 50已完成 90已取消 91退款中 92已退款 */
    private Integer orderStatus;

    /** 0未托管 1托管中 2已放款 3已退回 */
    private Integer fundStatus;

    /** 客户端幂等键；(buyer_id, idempotency_key) 唯一索引 */
    private String idempotencyKey;

    private Integer version;

    private LocalDateTime autoConfirmAt;

    private LocalDateTime createTime;

    private LocalDateTime payTime;

    private LocalDateTime shipTime;

    private LocalDateTime receiveTime;

    private LocalDateTime finishTime;

    // ---- 订单状态 ----

    public static final int ORDER_PENDING_PAYMENT = 10;
    public static final int ORDER_PAID = 20;
    public static final int ORDER_SHIPPED = 30;
    public static final int ORDER_RECEIVED = 40;
    public static final int ORDER_COMPLETED = 50;
    public static final int ORDER_CANCELLED = 90;
    public static final int ORDER_REFUNDING = 91;
    public static final int ORDER_REFUNDED = 92;

    // ---- 资金状态 ----

    public static final int FUND_NOT_ESCROWED = 0;
    public static final int FUND_ESCROWED = 1;
    public static final int FUND_RELEASED = 2;
    public static final int FUND_REFUNDED = 3;
}
