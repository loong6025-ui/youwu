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
