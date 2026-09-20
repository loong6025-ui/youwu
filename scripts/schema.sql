-- ============================================================================
-- 有物 YouWu —— 数据库建表脚本
--
-- 字符集：utf8mb4（注意：原脚本写成了 uftbmb4，是拼写错误，会导致建库失败）
-- 排序规则：utf8mb4_0900_ai_ci（MySQL 8 默认，对中文友好）
--
-- 本脚本按迭代阶段增量演进：
--   M0 地基加固  —— user、orders（临时）
--   M1 内容基座  —— post、item
--   M2 社交关系  —— post_like、post_collect、comment、follow
--   M3 交易闭环  —— trade_order、offer、dispute（orders 届时被替换）
--   M4 物灵      —— pet、pet_chat_*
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
-- 宝贝（二手商品）
--
-- 设计要点：
--   · 二手是【一物一价】，没有 SPU/SKU 概念，一件商品就是一条记录
--   · condition_lv 而非 condition —— condition 是 MySQL 保留字
--   · version 乐观锁：一物只能被一个人买走，并发下单靠它防超卖
-- ============================================================================
DROP TABLE IF EXISTS `item`;
CREATE TABLE `item`
(
    `id`             BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '宝贝ID',
    `seller_id`      BIGINT         NOT NULL COMMENT '卖家ID',
    `title`          VARCHAR(100)   NOT NULL COMMENT '标题',
    `description`    TEXT COMMENT '描述',
    `images`         JSON                    DEFAULT NULL COMMENT '图片地址数组',
    `category`       VARCHAR(32)             DEFAULT NULL COMMENT '分类',
    `price`          DECIMAL(10, 2) NOT NULL COMMENT '售价',
    `original_price` DECIMAL(10, 2)          DEFAULT NULL COMMENT '原价，用于展示折扣',
    `condition_lv`   TINYINT                 DEFAULT NULL COMMENT '成色 1-10',
    `negotiable`     TINYINT        NOT NULL DEFAULT 1 COMMENT '是否可小刀 0否 1是',
    `min_price`      DECIMAL(10, 2)          DEFAULT NULL COMMENT '卖家可接受的最低价（小刀下限）',
    `delivery`       TINYINT        NOT NULL DEFAULT 2 COMMENT '0面交 1邮寄 2都可',
    `status`         TINYINT        NOT NULL DEFAULT 0 COMMENT '0在售 1已锁定 2已售出 3下架',
    `version`        INT            NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `create_time`    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    KEY `idx_seller` (`seller_id`, `create_time`),
    KEY `idx_status_category` (`status`, `category`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='宝贝表';

-- ============================================================================
-- 帖子
--
-- ★ 本表是产品的核心抽象所在：
--   item_id 可空。为空 = 一条纯粹的分享；不为空 = 这条内容挂着一件在卖的宝贝。
--   发布时只用一个编辑器、一个开关，两者在同一条信息流里混排。
--   这样避免了"交易区 + 社区区"双引擎带来的两套治理、两套推荐。
-- ============================================================================
DROP TABLE IF EXISTS `post`;
CREATE TABLE `post`
(
    `id`            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '帖子ID',
    `user_id`       BIGINT       NOT NULL COMMENT '作者ID',
    `title`         VARCHAR(100) NOT NULL COMMENT '标题',
    `content`       TEXT COMMENT '正文',
    `images`        JSON                  DEFAULT NULL COMMENT '图片地址数组',
    `tags`          JSON                  DEFAULT NULL COMMENT '标签数组',
    `item_id`       BIGINT                DEFAULT NULL COMMENT '★关联的宝贝ID，为空即纯分享帖',
    `status`        TINYINT      NOT NULL DEFAULT 1 COMMENT '0草稿 1已发布 2已删除 3审核不通过',
    `view_count`    INT          NOT NULL DEFAULT 0 COMMENT '浏览数',
    `like_count`    INT          NOT NULL DEFAULT 0 COMMENT '点赞数',
    `collect_count` INT          NOT NULL DEFAULT 0 COMMENT '收藏数',
    `comment_count` INT          NOT NULL DEFAULT 0 COMMENT '评论数',
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    KEY `idx_user_time` (`user_id`, `create_time`),
    KEY `idx_status_time` (`status`, `create_time`),
    KEY `idx_item` (`item_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='帖子表';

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
