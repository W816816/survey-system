-- 答卷提交 / 我的答卷 / 单份回看 SQL（方案 §6.1、§9 第 4 步；验收 DM-04~DM-07 与 M3 回看）
-- 全部参数化（DM-19）。SqlLoader 会把语句体拼成一行，语句体内只能有整行 -- 注释，不得写行尾注释。

-- @findSheetForUpdate
-- DM-05：提交事务里先按 uk_survey_user 的维度加锁查重；查到即 40901，
-- 没查到而插入撞唯一索引时由 service 捕获 DuplicateKeyException 兜底。
SELECT id
FROM answer_sheet
WHERE survey_id = :surveyId AND user_id = :uid
FOR UPDATE

-- @insertSheet
-- DM-06：主表与明细同事务写入。submit_time 走 DEFAULT CURRENT_TIMESTAMP，
-- 会话时区由 JDBC URL 的 connectionTimeZone=Asia/Shanghai 统一（评审项 Z1）。
INSERT INTO answer_sheet (survey_id, user_id, duration_sec)
VALUES (:surveyId, :uid, :durationSec)

-- @insertDetail
-- DM-06：明细批量写入；选择题一行一选项，填空题一行（option_id 为 NULL）。
INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value)
VALUES (:sheetId, :questionId, :optionId, :textValue)

-- @listMine
-- DM-07/FR-06：我的答卷按 submit_time 倒序；只读，前端无编辑/删除入口。
SELECT a.id AS sheet_id, s.title AS survey_title, a.submit_time, a.duration_sec
FROM answer_sheet a
JOIN survey s ON s.id = a.survey_id
WHERE a.user_id = :uid
ORDER BY a.submit_time DESC, a.id DESC

-- @findOwnedSheet
-- §6.1 M3：单份答卷回看只允许本人；user_id 不符或不存在 → 查不到 → 404，不泄露存在性。
SELECT id, survey_id, user_id, submit_time, duration_sec
FROM answer_sheet
WHERE id = :sheetId AND user_id = :uid

-- @listDetailsBySheet
SELECT question_id, option_id, text_value
FROM answer_detail
WHERE sheet_id = :sheetId
ORDER BY id ASC

-- @findSurveyAnyState
-- FR-14/§4.3：回看不看问卷是否已逻辑删除，历史答卷仍能还原文案。
SELECT id, title, description
FROM survey
WHERE id = :id

-- @listSheetQuestions
-- 回看还原：包含 is_deleted=1 的题（逻辑删除只影响新答卷页，不影响历史还原）。
SELECT id, survey_id, type, title, is_required, sort_order, max_choice
FROM question
WHERE survey_id = :surveyId
ORDER BY sort_order ASC, id ASC

-- @listSheetOptions
-- 同上：包含逻辑删除的选项。
SELECT id, question_id, content, sort_order
FROM question_option
WHERE question_id IN (:questionIds)
ORDER BY question_id ASC, sort_order ASC, id ASC

-- @listChosenBySurvey
-- 导出用：整卷选项答案一次取回（sheet_id, question_id, option_id），避免逐卷查询。
SELECT d.sheet_id, d.question_id, d.option_id
FROM answer_detail d
JOIN answer_sheet a ON a.id = d.sheet_id
WHERE a.survey_id = :surveyId AND d.option_id IS NOT NULL
ORDER BY d.sheet_id ASC, d.question_id ASC, d.option_id ASC

-- @listTextBySurvey
-- 导出用：整卷填空答案一次取回（sheet_id, question_id, text_value）。
SELECT d.sheet_id, d.question_id, d.text_value
FROM answer_detail d
JOIN answer_sheet a ON a.id = d.sheet_id
WHERE a.survey_id = :surveyId AND d.option_id IS NULL
ORDER BY d.sheet_id ASC, d.question_id ASC
