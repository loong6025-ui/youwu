-- ============================================================================
-- 2026-12-03：临时 orders 表 → trade_order
--
-- 用于已存在的 youwu / youwu_test 库，不重建其他表。
-- 新库直接执行 scripts/schema.sql 即可。
-- ============================================================================

DROP TABLE IF EXISTS `orders`;
DROP TABLE IF EXISTS `trade_order`;

CREATE TABLE `trade_order`
(
    `id`              BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '订单ID',
    `order_no`        VARCHAR(32)    NOT NULL COMMENT '订单号，唯一索引兜底',
    `item_id`         BIGINT         NOT NULL COMMENT '商品ID',
    `buyer_id`        BIGINT         NOT NULL COMMENT '买家ID',
    `seller_id`       BIGINT         NOT NULL COMMENT '卖家ID',
    `amount`          DECIMAL(10, 2) NOT NULL COMMENT '成交金额',
    `order_status`    TINYINT        NOT NULL DEFAULT 10
        COMMENT '10待付款 20已付款 30已发货 40已签收 50已完成 90已取消 91退款中 92已退款',
    `fund_status`     TINYINT        NOT NULL DEFAULT 0
        COMMENT '★独立字段：0未托管 1托管中 2已放款 3已退回',
    `idempotency_key` VARCHAR(64)    NOT NULL COMMENT '客户端幂等键；重复请求返回同一订单',
    `version`         INT            NOT NULL DEFAULT 0 COMMENT '乐观锁版本号，后续扩展用',
    `auto_confirm_at` DATETIME                DEFAULT NULL COMMENT '超时自动确认时间',
    `create_time`     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `pay_time`        DATETIME                DEFAULT NULL COMMENT '支付时间',
    `ship_time`       DATETIME                DEFAULT NULL COMMENT '发货时间',
    `receive_time`    DATETIME                DEFAULT NULL COMMENT '签收时间',
    `finish_time`     DATETIME                DEFAULT NULL COMMENT '完成时间',
    UNIQUE KEY `uk_order_no` (`order_no`),
    UNIQUE KEY `uk_buyer_idem` (`buyer_id`, `idempotency_key`),
    KEY `idx_buyer` (`buyer_id`, `order_status`),
    KEY `idx_seller` (`seller_id`, `order_status`),
    KEY `idx_item` (`item_id`),
    KEY `idx_auto_confirm` (`order_status`, `auto_confirm_at`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='交易订单（订单状态与资金状态分离）';
