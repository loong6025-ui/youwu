-- ============================================================================
-- 2026-12-08：用户角色
--
-- GMV、订单数、数据质量属于经营数据，不能对所有登录用户开放。
-- 指标 / 数据质量 / 数据 Agent 接口统一要求 role = 'ADMIN'。
--
-- 执行：
--   mysql -uroot -p --default-character-set=utf8mb4 youwu \
--     < scripts/migrations/2026-12-08-user-role.sql
--
-- 把某个账号提升为管理员：
--   UPDATE youwu.`user` SET role = 'ADMIN' WHERE username = '你的用户名';
-- ============================================================================

SET NAMES utf8mb4;

ALTER TABLE `user`
    ADD COLUMN `role` VARCHAR(16) NOT NULL DEFAULT 'USER'
        COMMENT 'USER 普通用户 / ADMIN 数据管理员'
        AFTER `status`;
