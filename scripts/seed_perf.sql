-- =============================================================================
-- 在线问卷平台 · 第 8 步性能验收造数脚本（DM-18：1000 份答卷）
-- 对应方案：docs/技术方案.md §5.1、§9 第 8 步
--
-- 用途：
--   在测试库（推荐 survey_system_test 或独立库 survey_perf）生成 1 份压测专用已发布问卷、
--   1000 个压测用户（perf_u_0001 ~ perf_u_1000）、4 道题（2 单选 + 1 多选 + 1 填空）、
--   11 个选项、1000 份有效答卷（满足 uk_survey_user）与 4600 条答卷明细（满足 uk_sheet_q_opt）。
--
-- 约束与特性：
--   1. 不写 USE 语句，执行时在 mysql 命令行显式指定目标库（严禁直接写入演示主库 survey_system）。
--   2. 幂等可重复执行：脚本开头自动按外键逆序清理上一次压测数据，不触碰任何演示基线数据。
--   3. 依赖 MySQL 8.0+（使用 WITH RECURSIVE 生成 1..1000 序列）。
--
-- 执行示例（PowerShell / Git Bash）：
--   docker exec -i mysql-survey mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 \
--     survey_system_test < scripts/seed_perf.sql
--
-- 清理恢复基线：
--   请执行本文末尾「清理 SQL 段落」中的语句，即可彻底清除全部压测数据并还原测试库基线。
-- =============================================================================

SET NAMES utf8mb4 COLLATE utf8mb4_general_ci;
SET SESSION cte_max_recursion_depth = 2000;

START TRANSACTION;

-- -----------------------------------------------------------------------------
-- 1. 幂等前置清理（仅清理本脚本创建的压测问卷与 perf_u_% 用户，不碰演示基线）
-- -----------------------------------------------------------------------------
SET @perf_title := '[PERF_SEED_1000] 性能压测问卷（1000份答卷）';

DELETE d
FROM answer_detail d
JOIN answer_sheet a ON a.id = d.sheet_id
JOIN survey s ON s.id = a.survey_id
WHERE s.title = @perf_title;

DELETE a
FROM answer_sheet a
JOIN survey s ON s.id = a.survey_id
WHERE s.title = @perf_title;

DELETE o
FROM question_option o
JOIN question q ON q.id = o.question_id
JOIN survey s ON s.id = q.survey_id
WHERE s.title = @perf_title;

DELETE q
FROM question q
JOIN survey s ON s.id = q.survey_id
WHERE s.title = @perf_title;

DELETE FROM survey
WHERE title = @perf_title;

-- 若历史压测用户因异常残留答卷明细/答卷，一并按外键逆序清理
DELETE d
FROM answer_detail d
JOIN answer_sheet a ON a.id = d.sheet_id
JOIN sys_user u ON u.id = a.user_id
WHERE u.username LIKE 'perf\_u\_%';

DELETE a
FROM answer_sheet a
JOIN sys_user u ON u.id = a.user_id
WHERE u.username LIKE 'perf\_u\_%';

DELETE FROM sys_user
WHERE username LIKE 'perf\_u\_%';

-- -----------------------------------------------------------------------------
-- 2. 生成 1000 个压测用户（perf_u_0001 ~ perf_u_1000）
--    满足 answer_sheet.uk_survey_user(survey_id, user_id) 唯一约束
--    密码使用与演示环境一致的合法 BCrypt 哈希，且显式写入 can_publish = 0（§4.2）
-- -----------------------------------------------------------------------------
INSERT INTO sys_user (username, password, role, can_publish, status, create_time)
WITH RECURSIVE seq(n) AS (
    SELECT 1
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 1000
)
SELECT
    CONCAT('perf_u_', LPAD(n, 4, '0')),
    '$2a$10$omN9.mprntGrXYI3myXWeOBU3WZW9Mw5KfWdP3J.u6BH5AtCyPohm',
    'USER',
    0,
    1,
    TIMESTAMPADD(MINUTE, n, '2026-11-01 08:00:00')
FROM seq;

-- -----------------------------------------------------------------------------
-- 3. 创建 1 份压测专用已发布问卷 + 4 道题 + 11 个选项
-- -----------------------------------------------------------------------------
SET @creator_id := COALESCE(
    (SELECT id FROM sys_user WHERE username = 'admin' LIMIT 1),
    (SELECT MIN(id) FROM sys_user)
);

INSERT INTO survey (title, description, status, creator_id, is_deleted, create_time, update_time)
VALUES (
    @perf_title,
    'DM-18 非功能性能验收专用问卷（含单选、多选、填空，共 1000 份有效答卷与 4600 条明细）',
    1,
    @creator_id,
    0,
    '2026-11-01 08:30:00',
    '2026-11-01 08:30:00'
);
SET @perf_survey_id := LAST_INSERT_ID();

-- Q1：单选（4 选项，必填）
INSERT INTO question (survey_id, type, title, is_required, sort_order, max_choice, is_deleted)
VALUES (@perf_survey_id, 1, '您对本学期数据库原理课程的整体满意度如何？', 1, 1, NULL, 0);
SET @q1_id := LAST_INSERT_ID();

INSERT INTO question_option (question_id, content, sort_order, is_deleted) VALUES
    (@q1_id, '非常满意', 1, 0),
    (@q1_id, '比较满意', 2, 0),
    (@q1_id, '一般', 3, 0),
    (@q1_id, '有待改进', 4, 0);

SET @q1_o1 := (SELECT id FROM question_option WHERE question_id = @q1_id AND sort_order = 1);
SET @q1_o2 := (SELECT id FROM question_option WHERE question_id = @q1_id AND sort_order = 2);
SET @q1_o3 := (SELECT id FROM question_option WHERE question_id = @q1_id AND sort_order = 3);
SET @q1_o4 := (SELECT id FROM question_option WHERE question_id = @q1_id AND sort_order = 4);

-- Q2：单选（3 选项，必填）
INSERT INTO question (survey_id, type, title, is_required, sort_order, max_choice, is_deleted)
VALUES (@perf_survey_id, 1, '您每周投入本课程课外练习的时长约为？', 1, 2, NULL, 0);
SET @q2_id := LAST_INSERT_ID();

INSERT INTO question_option (question_id, content, sort_order, is_deleted) VALUES
    (@q2_id, '2小时以内', 1, 0),
    (@q2_id, '2~5小时', 2, 0),
    (@q2_id, '5小时以上', 3, 0);

SET @q2_o1 := (SELECT id FROM question_option WHERE question_id = @q2_id AND sort_order = 1);
SET @q2_o2 := (SELECT id FROM question_option WHERE question_id = @q2_id AND sort_order = 2);
SET @q2_o3 := (SELECT id FROM question_option WHERE question_id = @q2_id AND sort_order = 3);

-- Q3：多选（4 选项，必填，max_choice = 3）
INSERT INTO question (survey_id, type, title, is_required, sort_order, max_choice, is_deleted)
VALUES (@perf_survey_id, 2, '您认为哪些教学环节对掌握索引与事务最有帮助？（最多选3项）', 1, 3, 3, 0);
SET @q3_id := LAST_INSERT_ID();

INSERT INTO question_option (question_id, content, sort_order, is_deleted) VALUES
    (@q3_id, '课堂原理讲授', 1, 0),
    (@q3_id, 'MySQL 实操实验', 2, 0),
    (@q3_id, '课程大作业开发', 3, 0),
    (@q3_id, 'EXPLAIN 执行计划案例分析', 4, 0);

SET @q3_o1 := (SELECT id FROM question_option WHERE question_id = @q3_id AND sort_order = 1);
SET @q3_o2 := (SELECT id FROM question_option WHERE question_id = @q3_id AND sort_order = 2);
SET @q3_o3 := (SELECT id FROM question_option WHERE question_id = @q3_id AND sort_order = 3);
SET @q3_o4 := (SELECT id FROM question_option WHERE question_id = @q3_id AND sort_order = 4);

-- Q4：填空（非必填，80% 填写原文，20% 留空不写行，符合 BR-07）
INSERT INTO question (survey_id, type, title, is_required, sort_order, max_choice, is_deleted)
VALUES (@perf_survey_id, 3, '您对课程实验或大作业还有哪些改进建议？', 0, 4, NULL, 0);
SET @q4_id := LAST_INSERT_ID();

-- -----------------------------------------------------------------------------
-- 4. 生成 1000 份有效答卷（submit_time 按 1 分钟递增，duration_sec 35~284s）
-- -----------------------------------------------------------------------------
INSERT INTO answer_sheet (survey_id, user_id, submit_time, duration_sec)
SELECT
    @perf_survey_id,
    u.id,
    TIMESTAMPADD(MINUTE, CAST(SUBSTRING(u.username, 8) AS UNSIGNED), '2026-11-01 09:00:00'),
    35 + (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) * 17) MOD 250
FROM sys_user u
WHERE u.username LIKE 'perf\_u\_%'
ORDER BY u.username ASC;

-- -----------------------------------------------------------------------------
-- 5. 生成 4600 条答卷明细
--    - Q1 单选：1000 条（40% / 30% / 20% / 10%）
--    - Q2 单选：1000 条（35% / 45% / 20%）
--    - Q3 多选：1800 条（每份 1~3 项，严格 <= max_choice=3，且无重复选项）
--    - Q4 填空： 800 条（80% 填写文本，含逗号/双引号样本供 CSV 转义验收；20% 留空不落库）
-- -----------------------------------------------------------------------------

-- Q1 单选（1000 条）
INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value)
SELECT
    a.id,
    @q1_id,
    CASE
        WHEN (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) MOD 10) IN (1, 2, 3, 4) THEN @q1_o1
        WHEN (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) MOD 10) IN (5, 6, 7)    THEN @q1_o2
        WHEN (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) MOD 10) IN (8, 9)       THEN @q1_o3
        ELSE @q1_o4
    END,
    NULL
FROM answer_sheet a
JOIN sys_user u ON u.id = a.user_id
WHERE a.survey_id = @perf_survey_id;

-- Q2 单选（1000 条）
INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value)
SELECT
    a.id,
    @q2_id,
    CASE
        WHEN (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) MOD 20) BETWEEN 1 AND 7  THEN @q2_o1
        WHEN (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) MOD 20) BETWEEN 8 AND 16 THEN @q2_o2
        ELSE @q2_o3
    END,
    NULL
FROM answer_sheet a
JOIN sys_user u ON u.id = a.user_id
WHERE a.survey_id = @perf_survey_id;

-- Q3 多选第 1 项（100% 选择 -> 1000 条）
INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value)
SELECT a.id, @q3_id, @q3_o1, NULL
FROM answer_sheet a
WHERE a.survey_id = @perf_survey_id;

-- Q3 多选第 2 项（60% 选择 -> 600 条）
INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value)
SELECT a.id, @q3_id, @q3_o2, NULL
FROM answer_sheet a
JOIN sys_user u ON u.id = a.user_id
WHERE a.survey_id = @perf_survey_id
  AND (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) MOD 10) IN (1, 2, 3, 4, 5, 6);

-- Q3 多选第 3 项（10% 选择 -> 100 条）
INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value)
SELECT a.id, @q3_id, @q3_o3, NULL
FROM answer_sheet a
JOIN sys_user u ON u.id = a.user_id
WHERE a.survey_id = @perf_survey_id
  AND (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) MOD 10) = 1;

-- Q3 多选第 4 项（10% 选择，与第 3 项错开确保每份最多 3 项 -> 100 条）
INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value)
SELECT a.id, @q3_id, @q3_o4, NULL
FROM answer_sheet a
JOIN sys_user u ON u.id = a.user_id
WHERE a.survey_id = @perf_survey_id
  AND (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) MOD 10) = 2;

-- Q4 填空（80% 填写 -> 800 条；编号 MOD 5 = 0 留空不写行）
INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value)
SELECT
    a.id,
    @q4_id,
    NULL,
    CASE (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) MOD 4)
        WHEN 0 THEN CONCAT('建议增加索引调优与锁机制案例（样本 #', SUBSTRING(u.username, 8), '）')
        WHEN 1 THEN CONCAT('实验环境很顺畅, 希望补充"事务隔离级别"对比演示 #', SUBSTRING(u.username, 8))
        WHEN 2 THEN CONCAT('大作业分期节奏清晰，答辩准备更有方向 #', SUBSTRING(u.username, 8))
        ELSE CONCAT('课程内容扎实，希望增加复杂 SQL 优化练习 #', SUBSTRING(u.username, 8))
    END
FROM answer_sheet a
JOIN sys_user u ON u.id = a.user_id
WHERE a.survey_id = @perf_survey_id
  AND (CAST(SUBSTRING(u.username, 8) AS UNSIGNED) MOD 5) <> 0;

COMMIT;

-- -----------------------------------------------------------------------------
-- 6. 造数结果复核
-- -----------------------------------------------------------------------------
SELECT
    @perf_survey_id AS perf_survey_id,
    (SELECT COUNT(*) FROM sys_user WHERE username LIKE 'perf\_u\_%') AS perf_users,
    (SELECT COUNT(*) FROM question WHERE survey_id = @perf_survey_id) AS perf_questions,
    (SELECT COUNT(*) FROM question_option o JOIN question q ON q.id = o.question_id WHERE q.survey_id = @perf_survey_id) AS perf_options,
    (SELECT COUNT(*) FROM answer_sheet WHERE survey_id = @perf_survey_id) AS perf_sheets,
    (SELECT COUNT(*) FROM answer_detail d JOIN answer_sheet a ON a.id = d.sheet_id WHERE a.survey_id = @perf_survey_id) AS perf_details;


-- =============================================================================
-- 清理 SQL 段落（压测完成后执行以下语句，按外键逆序彻底还原测试库基线）
--
-- SET NAMES utf8mb4 COLLATE utf8mb4_general_ci;
-- START TRANSACTION;
-- SET @perf_title := '[PERF_SEED_1000] 性能压测问卷（1000份答卷）';
--
-- DELETE d FROM answer_detail d
-- JOIN answer_sheet a ON a.id = d.sheet_id
-- JOIN survey s ON s.id = a.survey_id
-- WHERE s.title = @perf_title;
--
-- DELETE a FROM answer_sheet a
-- JOIN survey s ON s.id = a.survey_id
-- WHERE s.title = @perf_title;
--
-- DELETE o FROM question_option o
-- JOIN question q ON q.id = o.question_id
-- JOIN survey s ON s.id = q.survey_id
-- WHERE s.title = @perf_title;
--
-- DELETE q FROM question q
-- JOIN survey s ON s.id = q.survey_id
-- WHERE s.title = @perf_title;
--
-- DELETE FROM survey WHERE title = @perf_title;
--
-- DELETE d FROM answer_detail d
-- JOIN answer_sheet a ON a.id = d.sheet_id
-- JOIN sys_user u ON u.id = a.user_id
-- WHERE u.username LIKE 'perf\_u\_%';
--
-- DELETE a FROM answer_sheet a
-- JOIN sys_user u ON u.id = a.user_id
-- WHERE u.username LIKE 'perf\_u\_%';
--
-- DELETE FROM sys_user WHERE username LIKE 'perf\_u\_%';
-- COMMIT;
-- =============================================================================
