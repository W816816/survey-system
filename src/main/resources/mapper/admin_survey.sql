-- 管理端问卷 / 题目 / 选项 SQL（方案 §6.2、§9 第 3 步；验收 DM-08~DM-12、§4.3 删除规则、§4.1 入口口径）
-- 全部参数化（DM-19）。注意：SqlLoader 会把语句体拼成一行，所以语句体内只能有整行 -- 注释，不得写行尾注释。
-- /*filters*/ 是筛选槽位，由 AdminSurveyMapper 拼「AND 列 = :命名参数」这类固定片段，用户输入一律走参数，不做字符串拼接。

-- @insertSurvey
-- DM-08/FR-07：新建问卷一律 status=0（草稿）；creator_id 由调用方给定，/my-admin 强制写当前用户（§4.1）。
INSERT INTO survey (title, description, status, creator_id, is_deleted)
VALUES (:title, :description, :status, :creatorId, 0)

-- @findSurveyById
-- 管理员视角（/api/admin/**）：不按创建人过滤，§4.1「管理员可管理全部问卷」。
-- 列形状与 @listSurveyWhere 一致（含题数/答卷数）：编辑页要按 sheet_count 判 §4.3 的题型锁定与删除方式。
SELECT s.id, s.title, s.description, s.status, s.creator_id, u.username AS creator_name,
       s.create_time, s.update_time,
       (SELECT COUNT(1) FROM question q WHERE q.survey_id = s.id AND q.is_deleted = 0) AS question_count,
       (SELECT COUNT(1) FROM answer_sheet a WHERE a.survey_id = s.id) AS sheet_count
FROM survey s
LEFT JOIN sys_user u ON u.id = s.creator_id
WHERE s.id = :id AND s.is_deleted = 0

-- @findSurveyByIdAndCreator
-- /api/my-admin/** 归属校验（§4.1）：非本人创建的问卷直接查不到 → 40401，不向越权者泄露「问卷存在」。
SELECT s.id, s.title, s.description, s.status, s.creator_id, u.username AS creator_name,
       s.create_time, s.update_time,
       (SELECT COUNT(1) FROM question q WHERE q.survey_id = s.id AND q.is_deleted = 0) AS question_count,
       (SELECT COUNT(1) FROM answer_sheet a WHERE a.survey_id = s.id) AS sheet_count
FROM survey s
LEFT JOIN sys_user u ON u.id = s.creator_id
WHERE s.id = :id AND s.creator_id = :creatorId AND s.is_deleted = 0

-- @listSurveyWhere
-- FR-07 管理端列表前缀：带题数、答卷数（前端据此决定删除方式与「锁定题型」提示）与创建人用户名。
SELECT s.id, s.title, s.description, s.status, s.creator_id, u.username AS creator_name,
       s.create_time, s.update_time,
       (SELECT COUNT(1) FROM question q WHERE q.survey_id = s.id AND q.is_deleted = 0) AS question_count,
       (SELECT COUNT(1) FROM answer_sheet a WHERE a.survey_id = s.id) AS sheet_count
FROM survey s
LEFT JOIN sys_user u ON u.id = s.creator_id
WHERE s.is_deleted = 0 /*filters*/

-- @listSurveyOrder
-- 列表尾部：按创建时间倒序（同值按 id 倒序保证分页稳定），分页走 LIMIT/OFFSET 参数。
ORDER BY s.create_time DESC, s.id DESC
LIMIT :limit OFFSET :offset

-- @countSurveyWhere
-- 分页总数，与 @listSurveyWhere 同一套过滤条件。
SELECT COUNT(1)
FROM survey s
WHERE s.is_deleted = 0 /*filters*/

-- @updateSurvey
-- DM-08：编辑只动标题与描述，status 不在此处修改（状态必须走 publish/close/reopen，DM-10）。
-- 显式写 update_time：PUT 是全量覆盖，前端提交的正是当前行，MySQL 的 ON UPDATE 在「值未变」时不会刷新。
UPDATE survey
SET title = :title, description = :description, update_time = NOW()
WHERE id = :id AND is_deleted = 0

-- @updateSurveyStatus
-- DM-10：带 status = :from 的 CAS 更新，并发下只有一个请求能完成转移，另一个拿到 0 行 → 40903。
UPDATE survey
SET status = :to, update_time = NOW()
WHERE id = :id AND status = :from AND is_deleted = 0

-- @softDeleteSurvey
-- FR-09/DM-10：问卷本身的删除永远是逻辑删除，与题目/选项的删除规则（§4.3）相互独立。
UPDATE survey
SET is_deleted = 1, update_time = NOW()
WHERE id = :id AND is_deleted = 0

-- @countSheets
-- §4.3 判定「有答卷」的唯一依据；answer_sheet 无删除位，行数即历史答卷数。
SELECT COUNT(1) FROM answer_sheet WHERE survey_id = :surveyId

-- @listPublishableQuestions
-- DM-09/BR-04 发布校验：一条 SQL 取回未删除题目的类型、题干与有效选项数，避免逐题查询。
SELECT q.id, q.type, q.title, q.sort_order,
       (SELECT COUNT(1) FROM question_option o WHERE o.question_id = q.id AND o.is_deleted = 0) AS option_count
FROM question q
WHERE q.survey_id = :surveyId AND q.is_deleted = 0
ORDER BY q.sort_order ASC, q.id ASC

-- @maxQuestionSort
-- FR-10：批量加题的起始序号，现有最大 sort_order（空卷为 0）。
SELECT COALESCE(MAX(sort_order), 0) FROM question WHERE survey_id = :surveyId AND is_deleted = 0

-- @insertQuestion
-- FR-10/DM-11：sort_order 由 service 递增分配（同事务内连续插入）。
INSERT INTO question (survey_id, type, title, is_required, sort_order, max_choice, is_deleted)
VALUES (:surveyId, :type, :title, :isRequired, :sortOrder, :maxChoice, 0)

-- @findQuestionById
SELECT id, survey_id, type, title, is_required, sort_order, max_choice
FROM question
WHERE id = :id AND is_deleted = 0

-- @listQuestionsAdmin
-- 管理端题目列表：与前台同样过滤 is_deleted=0（§4.3 逻辑删除的题不再出现），额外带 sort_order 供排序。
SELECT id, survey_id, type, title, is_required, sort_order, max_choice
FROM question
WHERE survey_id = :surveyId AND is_deleted = 0
ORDER BY sort_order ASC, id ASC

-- @listOptionsAdmin
-- 一次取回整卷选项（IN 参数化，避免 N+1），按 sort_order 升序 → 前端据此渲染 A/B/C/D。
SELECT id, question_id, content, sort_order
FROM question_option
WHERE question_id IN (:questionIds) AND is_deleted = 0
ORDER BY question_id ASC, sort_order ASC, id ASC

-- @findOptionById
SELECT id, question_id, content, sort_order
FROM question_option
WHERE id = :id AND is_deleted = 0

-- @updateQuestionText
-- DM-12：有答卷时只允许改题干/必填位/多选上限，type 不在此列（题型锁定）；无答卷时改题型走 changeQuestionType。
UPDATE question
SET title = :title, is_required = :isRequired, max_choice = :maxChoice
WHERE id = :id AND is_deleted = 0

-- @changeQuestionType
-- §4.3 第一/三档（无答卷）：题型允许修改，与 updateQuestionText 分开写，避免「有答卷」时误走这条路。
UPDATE question
SET type = :type, title = :title, is_required = :isRequired, max_choice = :maxChoice
WHERE id = :id AND is_deleted = 0 AND type = :expectType

-- @softDeleteQuestion
-- §4.3 第二档：有答卷时题目只能逻辑删除，历史答卷按 question_id 仍可还原。
UPDATE question SET is_deleted = 1 WHERE id = :id AND is_deleted = 0

-- @softDeleteQuestionOptions
-- 题目逻辑删除时连带选项，避免「题已删、选项还在」的中间态。
UPDATE question_option SET is_deleted = 1 WHERE question_id = :questionId AND is_deleted = 0

-- @hardDeleteQuestionOptions
-- §4.3 第一/三档（无答卷）：允许物理删除，先删选项再删题（fk_opt_q 外键约束）。
DELETE FROM question_option WHERE question_id = :questionId

-- @hardDeleteQuestion
DELETE FROM question WHERE id = :id AND is_deleted = 0

-- @listQuestionOrder
-- DM-11 排序：取回 sort_order 序列（升序），move 在内存交换相邻两项后整批重排。
-- 列形状须与 QUESTION_MAPPER 读取的列一致（本类复用同一 mapper），故取全列而非只取 id/sort_order。
SELECT id, survey_id, type, title, is_required, sort_order, max_choice
FROM question WHERE survey_id = :surveyId AND is_deleted = 0
ORDER BY sort_order ASC, id ASC

-- @renumberQuestion
-- DM-11：整批重排为 1..N，无空号；带 survey_id 条件，防止跨卷改题。
UPDATE question SET sort_order = :sort WHERE id = :id AND survey_id = :surveyId

-- @insertOption
INSERT INTO question_option (question_id, content, sort_order, is_deleted)
VALUES (:questionId, :content, :sortOrder, 0)

-- @updateOptionContent
-- DM-12：有答卷时选项只允许改文案（content），故本语句不含其他列。
UPDATE question_option SET content = :content WHERE id = :id AND is_deleted = 0

-- @softDeleteOption
UPDATE question_option SET is_deleted = 1 WHERE id = :id AND is_deleted = 0

-- @hardDeleteOption
DELETE FROM question_option WHERE id = :id AND is_deleted = 0

-- @maxOptionSort
SELECT COALESCE(MAX(sort_order), 0) FROM question_option WHERE question_id = :questionId AND is_deleted = 0

-- @listOptionOrder
-- 列形状须与 OPTION_MAPPER 读取的列一致（同上）。
SELECT id, question_id, content, sort_order
FROM question_option WHERE question_id = :questionId AND is_deleted = 0
ORDER BY sort_order ASC, id ASC

-- @renumberOption
UPDATE question_option SET sort_order = :sort WHERE id = :id AND question_id = :questionId
