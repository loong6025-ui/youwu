-- ============================================================================
-- 2026-12-07：物灵多只 + 独立上下文
-- 一个用户可以养多只物灵；每只物灵有自己的对话上下文，不共享。
-- ============================================================================

SET NAMES utf8mb4;

ALTER TABLE `pet_profile` DROP INDEX `uk_user`;
ALTER TABLE `pet_profile`
    ADD COLUMN `is_active` TINYINT NOT NULL DEFAULT 1 COMMENT '1当前使用 0其他',
    ADD COLUMN `memory_json` JSON DEFAULT NULL COMMENT '个性化记忆：兴趣/偏好/备注',
    ADD INDEX `idx_user_active` (`user_id`, `is_active`);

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
