-- 管理端问卷统计 SQL（方案 §4.9、§6.2、§9 第 6 步；验收 DM-15）
-- 全部参数化（DM-19）。SqlLoader 会把语句体拼成一行，语句体内只能有整行 -- 注释，不得写行尾注释。
-- 说明：answer_sheet 在建表脚本中无 is_deleted 字段（答卷不可删除，BR-11），有效答卷即属于该问卷的全部 answer_sheet 行。

-- @countSheets
-- §4.9 / BR-12：统计分母 = 该问卷的有效答卷数（COUNT(DISTINCT id)）。
SELECT COUNT(DISTINCT id)
FROM answer_sheet
WHERE survey_id = :surveyId

-- @listStatQuestions
-- §4.3 逻辑删除还原：查询该问卷全部题目（含 is_deleted=1），由 StatService 判定未删题全保留、已删题有答卷引用才还原并标注「（已删除）」。
SELECT id, survey_id, type, title, is_required, sort_order, max_choice, is_deleted
FROM question
WHERE survey_id = :surveyId
ORDER BY sort_order ASC, id ASC

-- @listStatOptions
-- §4.3 逻辑删除还原：一次取回整卷全部选项（含 is_deleted=1），避免 N+1。
SELECT id, question_id, content, sort_order, is_deleted
FROM question_option
WHERE question_id IN (:questionIds)
ORDER BY question_id ASC, sort_order ASC, id ASC

-- @countOptionChoices
-- §4.9 / DM-15：按题与选项统计勾选的有效答卷人数（COUNT(DISTINCT d.sheet_id)），而非明细行数。
SELECT d.question_id, d.option_id, COUNT(DISTINCT d.sheet_id) AS chosen_count
FROM answer_sheet a
JOIN answer_detail d ON d.sheet_id = a.id
WHERE a.survey_id = :surveyId
  AND d.option_id IS NOT NULL
GROUP BY d.question_id, d.option_id

-- @countQuestionRespondents
-- 每道题的有效作答答卷数（选择题有选项或填空题有非空文本），同时用于判定已逻辑删除题目是否被有效答卷引用。
-- MySQL 的 TRIM() 默认只去空格、不去 \t/\r/\n，因此先替换为普通空格再 TRIM，确保纯空白（含制表符/换行）不计入。
SELECT d.question_id, COUNT(DISTINCT d.sheet_id) AS respondent_count
FROM answer_sheet a
JOIN answer_detail d ON d.sheet_id = a.id
WHERE a.survey_id = :surveyId
  AND (
    d.option_id IS NOT NULL
    OR (
      d.text_value IS NOT NULL
      AND TRIM(REPLACE(REPLACE(REPLACE(d.text_value, '\t', ' '), '\r', ' '), '\n', ' ')) <> ''
    )
  )
GROUP BY d.question_id

-- @listTextAnswers
-- DM-15：填空题有效原文列表（排除空值与纯空白，含空格/制表符/换行），按提交时间倒序、明细 id 倒序保持稳定。
SELECT d.question_id, d.text_value
FROM answer_sheet a
JOIN answer_detail d ON d.sheet_id = a.id
WHERE a.survey_id = :surveyId
  AND d.option_id IS NULL
  AND d.text_value IS NOT NULL
  AND TRIM(REPLACE(REPLACE(REPLACE(d.text_value, '\t', ' '), '\r', ' '), '\n', ' ')) <> ''
ORDER BY a.submit_time DESC, d.id DESC
