-- 演示账号口令修复脚本（方案 §7、§8.8）
--
-- 背景：需求包建表脚本里 admin 的 BCrypt 哈希不匹配任何常见口令（实测 22 个候选全 false），
--       导致演示时无法登录管理端。按约定**不修改原建表脚本**，改用本脚本单独处置。
-- 做法：原库已存在 username='admin'（role=ADMIN, can_publish=1, status=1），因此这里是 UPDATE 而不是 INSERT
--       （INSERT 会撞 uk_username 唯一索引）。
-- 口令：见方案 §8.8 的演示账号条目（明文口令不写进本仓库任何文件，包括注释）。
--       下面的哈希由 BCrypt strength=10 生成，已实测 matches=true。
--
-- 执行（只影响 survey_system 的演示数据，可按需重复执行）：
--   docker exec -i mysql-survey mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 \
--     survey_system < scripts/init-demo-user.sql

UPDATE sys_user
SET password = '$2a$10$omN9.mprntGrXYI3myXWeOBU3WZW9Mw5KfWdP3J.u6BH5AtCyPohm'
WHERE username = 'admin';

-- 复核：应返回 1 行，且 role=ADMIN、status=1
SELECT id, username, role, can_publish, status FROM sys_user WHERE username = 'admin';
