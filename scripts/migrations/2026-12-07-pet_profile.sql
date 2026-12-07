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
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_user` (`user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='物灵档案';
