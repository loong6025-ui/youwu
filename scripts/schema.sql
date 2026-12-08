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
--   M3 交易闭环  —— trade_order、offer、dispute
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
    `role`         VARCHAR(16)  NOT NULL DEFAULT 'USER' COMMENT 'USER 普通用户 / ADMIN 数据管理员',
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
-- 交易订单
--
-- 设计要点：
--   · 订单状态（order_status）与资金状态（fund_status）分离
--     —— 纠纷期间订单可能停在"已签收"，但资金必须仍在托管中
--   · 一物一价：item.status 由 0 在售 → 1 锁定 → 2 已售出
--   · 幂等：order_no 唯一 + (buyer_id, idempotency_key) 唯一
--   · 所有状态变更用 UPDATE ... WHERE order_status = 期望值，靠影响行数判断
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

-- ============================================================================
-- 事务性发件箱
--
-- 业务事务把「要发出去的事件」和业务数据写在同一个 MySQL 事务里；
-- 发布器再异步把 status=0 的行发到 Kafka。解决 MySQL/Kafka 双写不一致。
-- ============================================================================
DROP TABLE IF EXISTS `outbox`;
CREATE TABLE `outbox`
(
    `id`            BIGINT PRIMARY KEY AUTO_INCREMENT,
    `event_id`      CHAR(36)    NOT NULL COMMENT '全局事件ID，消费端幂等去重',
    `event_type`    VARCHAR(64) NOT NULL COMMENT '事件类型',
    `partition_key` VARCHAR(64) NOT NULL DEFAULT '' COMMENT 'Kafka key，通常为 userId',
    `payload`       JSON        NOT NULL COMMENT '完整事件信封 JSON',
    `status`        TINYINT     NOT NULL DEFAULT 0 COMMENT '0待发送 1已发送 2失败',
    `retry_count`   INT         NOT NULL DEFAULT 0,
    `next_retry_at` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `created_at`    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `sent_at`       DATETIME             DEFAULT NULL,
    UNIQUE KEY `uk_event_id` (`event_id`),
    KEY `idx_status_next` (`status`, `next_retry_at`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='事务性发件箱';

-- ============================================================================
-- 2026-12-04：指标字典 metric_def
--
-- 一个指标一个 code、一个口径、一个 SQL 模板、一个 owner、一个版本。
-- Agent 只能按 code 查，不能自由写 SQL。
-- ============================================================================

SET NAMES utf8mb4;

DROP TABLE IF EXISTS `metric_def`;
CREATE TABLE `metric_def`
(
    `id`           BIGINT PRIMARY KEY AUTO_INCREMENT,
    `code`         VARCHAR(64)  NOT NULL COMMENT '指标编码，如 gmv',
    `name`         VARCHAR(64)  NOT NULL,
    `description`  VARCHAR(255)          DEFAULT NULL,
    `definition`   TEXT         NOT NULL COMMENT '业务口径，人话',
    `sql_template` TEXT         NOT NULL COMMENT '预定义 SQL 模板，只允许 :start/:end 参数',
    `grain`        VARCHAR(16)  NOT NULL DEFAULT 'day',
    `dimensions`   JSON                  DEFAULT NULL,
    `unit`         VARCHAR(16)           DEFAULT NULL,
    `owner`        VARCHAR(64)           DEFAULT NULL,
    `version`      INT          NOT NULL DEFAULT 1,
    `status`       TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_code_version` (`code`, `version`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='指标字典';

INSERT IGNORE INTO `metric_def`
(`code`, `name`, `description`, `definition`, `sql_template`, `grain`, `dimensions`, `unit`, `owner`, `version`, `status`)
VALUES
('dau', '日活跃用户数', '按天去重的访问用户数',
 '当天有 app_open 事件的去重 user_id 数',
 'SELECT toDate(minute) AS dt, uniqMerge(uv) AS value FROM youwu.metrics_1m WHERE metric = ''app_open'' AND minute >= :start AND minute < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '人', 'data-platform', 1, 1),

('pv', '浏览量', '信息流曝光次数',
 'feed_impression 事件总数',
 'SELECT toDate(minute) AS dt, countMerge(cnt) AS value FROM youwu.metrics_1m WHERE metric = ''feed_impression'' AND minute >= :start AND minute < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '次', 'data-platform', 1, 1),

('post_cnt', '发帖数', '成功发布的帖子数',
 'post_created 事件总数',
 'SELECT toDate(minute) AS dt, countMerge(cnt) AS value FROM youwu.metrics_1m WHERE metric = ''post_created'' AND minute >= :start AND minute < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '条', 'data-platform', 1, 1),

('order_cnt', '支付订单数', '成功支付的订单数（只统计真实业务事件）',
 'order_paid 事件总数；排除 trace_id 以 seed- 开头的压测数据',
 'SELECT toDate(occurred_at) AS dt, count() AS value FROM youwu.events WHERE event_type = ''order_paid'' AND trace_id NOT LIKE ''seed-%'' AND occurred_at >= :start AND occurred_at < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '单', 'data-platform', 2, 1),

('gmv', '成交额', '已支付订单金额之和（只统计真实业务事件）',
 'order_paid 事件的 amount 求和；排除 trace_id 以 seed- 开头的压测数据',
 'SELECT toDate(occurred_at) AS dt, sum(amount) AS value FROM youwu.events WHERE event_type = ''order_paid'' AND trace_id NOT LIKE ''seed-%'' AND occurred_at >= :start AND occurred_at < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '元', 'data-platform', 2, 1),

('feed_ctr', '信息流点击率', '点击 / 曝光',
 'feed_click 事件数 / feed_impression 事件数',
 'SELECT toDate(minute) AS dt, countMergeIf(cnt, metric = ''feed_click'') / nullIf(countMergeIf(cnt, metric = ''feed_impression''), 0) AS value FROM youwu.metrics_1m WHERE metric IN (''feed_click'', ''feed_impression'') AND minute >= :start AND minute < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '%', 'data-platform', 1, 1),

('ai_call_cnt', 'AI 调用次数', '物灵/数据 Agent 的对话次数',
 'ai_chat_started 事件总数',
 'SELECT toDate(minute) AS dt, countMerge(cnt) AS value FROM youwu.metrics_1m WHERE metric = ''ai_chat_started'' AND minute >= :start AND minute < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '次', 'data-platform', 1, 1),

('pay_rate', '支付转化率', '支付订单数 / 创建订单数（只统计真实业务事件）',
 'order_paid 事件数 / order_created 事件数；排除 trace_id 以 seed- 开头的压测数据',
 'SELECT toDate(occurred_at) AS dt, countIf(event_type = ''order_paid'') / nullIf(countIf(event_type = ''order_created''), 0) AS value FROM youwu.events WHERE event_type IN (''order_paid'', ''order_created'') AND trace_id NOT LIKE ''seed-%'' AND occurred_at >= :start AND occurred_at < :end GROUP BY dt ORDER BY dt',
 'day', '["dt"]', '%', 'data-platform', 2, 1);

-- ============================================================================
-- 2026-12-07：物灵档案
-- 一个用户一只物灵；人格卡和形象参数存 JSON。
-- ============================================================================

SET NAMES utf8mb4;

DROP TABLE IF EXISTS `pet_profile`;
CREATE TABLE `pet_profile`
(
    `id`            BIGINT PRIMARY KEY AUTO_INCREMENT,
    `user_id`       BIGINT       NOT NULL,
    `name`          VARCHAR(50)  NOT NULL,
    `species`       VARCHAR(32)  NOT NULL,
    `tagline`       VARCHAR(200)          DEFAULT NULL,
    `persona_json`  JSON         NOT NULL COMMENT '人格卡：性格/说话风格/价值观',
    `avatar_params` JSON         NOT NULL COMMENT '形象参数：palette/eyes/ears/accent',
    `is_active`     TINYINT      NOT NULL DEFAULT 1 COMMENT '1当前使用 0其他',
    `memory_json`   JSON                  DEFAULT NULL COMMENT '个性化记忆：兴趣/偏好/备注',
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY `idx_user_active` (`user_id`, `is_active`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='物灵档案';

DROP TABLE IF EXISTS `pet_chat_message`;
CREATE TABLE `pet_chat_message`
(
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `pet_id`      BIGINT      NOT NULL,
    `user_id`     BIGINT      NOT NULL,
    `role`        VARCHAR(16) NOT NULL COMMENT 'user/pet',
    `content`     TEXT        NOT NULL,
    `mode`        VARCHAR(16)          DEFAULT NULL,
    `create_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY `idx_pet_time` (`pet_id`, `create_time`),
    KEY `idx_user` (`user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='物灵对话消息（按 pet_id 隔离上下文）';

-- ============================================================================
-- 2026-12-07：互动与关注
-- 帖子点赞/收藏的用户状态，以及关注关系。
-- 计数展示仍以 post.like_count / collect_count 为准，状态表保证幂等。
-- ============================================================================

SET NAMES utf8mb4;

DROP TABLE IF EXISTS `post_like`;
CREATE TABLE `post_like`
(
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `user_id`     BIGINT   NOT NULL,
    `post_id`     BIGINT   NOT NULL,
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_user_post` (`user_id`, `post_id`),
    KEY `idx_post` (`post_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='帖子点赞';

DROP TABLE IF EXISTS `post_collect`;
CREATE TABLE `post_collect`
(
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `user_id`     BIGINT   NOT NULL,
    `post_id`     BIGINT   NOT NULL,
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_user_post` (`user_id`, `post_id`),
    KEY `idx_post` (`post_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='帖子收藏';

DROP TABLE IF EXISTS `follow`;
CREATE TABLE `follow`
(
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `follower_id` BIGINT   NOT NULL,
    `followee_id` BIGINT   NOT NULL,
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_follower_followee` (`follower_id`, `followee_id`),
    KEY `idx_followee` (`followee_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='关注关系';

-- ============================================================================
-- 2026-12-07：评论 + 数据质量规则/结果
-- ============================================================================

SET NAMES utf8mb4;

DROP TABLE IF EXISTS `comment`;
CREATE TABLE `comment`
(
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `post_id`     BIGINT       NOT NULL,
    `user_id`     BIGINT       NOT NULL,
    `content`     VARCHAR(500) NOT NULL,
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '1正常 2已删除',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY `idx_post_time` (`post_id`, `create_time`),
    KEY `idx_user` (`user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='帖子评论';

DROP TABLE IF EXISTS `dq_rule`;
CREATE TABLE `dq_rule`
(
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `code`        VARCHAR(64)  NOT NULL,
    `name`        VARCHAR(128) NOT NULL,
    `target`      VARCHAR(64)  NOT NULL,
    `rule_type`   VARCHAR(32)  NOT NULL COMMENT 'freshness/volume/duplicate/reconcile',
    `config`      JSON         NOT NULL,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_code` (`code`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='数据质量规则';

INSERT IGNORE INTO `dq_rule` (`code`, `name`, `target`, `rule_type`, `config`, `status`)
VALUES
('events_freshness', '事件新鲜度', 'events', 'freshness', '{"maxAgeSeconds":600}', 1),
('events_volume', '事件量级波动', 'events', 'volume', '{"tolerance":0.3}', 1),
('events_duplicate', '事件重复率', 'events', 'duplicate', '{"maxRate":0.001}', 1),
('gmv_reconcile', 'GMV 对账', 'trade_order', 'reconcile', '{"maxDiff":0.01}', 1);

DROP TABLE IF EXISTS `dq_result`;
CREATE TABLE `dq_result`
(
    `id`             BIGINT PRIMARY KEY AUTO_INCREMENT,
    `rule_code`      VARCHAR(64) NOT NULL,
    `check_date`     DATE        NOT NULL,
    `status`         VARCHAR(16) NOT NULL COMMENT 'PASS/WARN/FAIL',
    `actual_value`   VARCHAR(255)         DEFAULT NULL,
    `expected_value` VARCHAR(255)         DEFAULT NULL,
    `detail`         TEXT,
    `checked_at`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY `idx_rule_date` (`rule_code`, `check_date`),
    KEY `idx_checked` (`checked_at`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='数据质量检查结果';
