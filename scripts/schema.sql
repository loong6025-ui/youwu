-- ============================================================================
-- 有物 YouWu —— 数据库建表脚本
--
-- 字符集：utf8mb4（注意：原脚本写成了 uftbmb4，是拼写错误，会导致建库失败）
-- 排序规则：utf8mb4_0900_ai_ci（MySQL 8 默认，对中文友好）
--
-- 说明：本脚本按迭代阶段增量演进，当前处于 M0（地基加固），
--       只包含 user 与订单的临时模型。信息流、商品、物灵等表在 M1/M3/M4 补充。
-- ============================================================================

CREATE DATABASE IF NOT EXISTS `youwu`
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_0900_ai_ci;

USE `youwu`;

-- ============================================================================
-- 用户
-- ============================================================================
DROP TABLE IF EXISTS `user`;
CREATE TABLE `user`
(
    `id`           BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '用户ID',
    `username`     VARCHAR(50)  NOT NULL COMMENT '用户名，登录用',
    `password`     VARCHAR(100) NOT NULL COMMENT 'BCrypt 哈希，永不可逆，接口不得回显',
    `nickname`     VARCHAR(50)  NOT NULL COMMENT '昵称',
    `avatar_url`   VARCHAR(255)          DEFAULT NULL COMMENT '头像地址',
    `bio`          VARCHAR(200)          DEFAULT NULL COMMENT '个人简介',
    `phone`        VARCHAR(255)          DEFAULT NULL COMMENT '手机号，AES-GCM 加密存储，接口只返回掩码',
    `credit_score` INT          NOT NULL DEFAULT 100 COMMENT '信用分 0-150，初始 100',
    `status`       TINYINT      NOT NULL DEFAULT 0 COMMENT '0正常 1封禁',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY `uk_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='用户表';

-- ============================================================================
-- 订单（临时模型）
--
-- ⚠️ M3 会被 trade_order 整体替换。当前模型缺少 buyer/seller/item 维度，
--    无法支撑二手交易，且把"订单状态"与"资金状态"挤在一个 status 字段里，
--    表达不了"纠纷期间订单已签收但资金锁定"这个中间态。
-- ============================================================================
DROP TABLE IF EXISTS `orders`;
CREATE TABLE `orders`
(
    `id`           BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '订单ID',
    `user_id`      BIGINT         NOT NULL COMMENT '用户ID',
    `order_no`     VARCHAR(32)    NOT NULL COMMENT '订单号，唯一索引兜底幂等',
    `product_name` VARCHAR(200)   NOT NULL COMMENT '商品名',
    `amount`       DECIMAL(10, 2) NOT NULL COMMENT '金额。用 DECIMAL 而非 DOUBLE，避免浮点误差',
    `status`       TINYINT        NOT NULL DEFAULT 0 COMMENT '0待支付 1已支付 2已完成',
    `create_time`  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `pay_time`     DATETIME                DEFAULT NULL COMMENT '支付时间',
    UNIQUE KEY `uk_order_no` (`order_no`),
    KEY `idx_user_time` (`user_id`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='订单表（临时，M3 替换为 trade_order）';
