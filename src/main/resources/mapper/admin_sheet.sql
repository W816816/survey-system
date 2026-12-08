-- 管理端答卷查询（方案 §6.2 / §9 第 5 步；验收 DM-13）
-- SQL 全部参数化，禁止拼接注入；表/列名硬编码。

-- @countSheets
-- 分页总数：与 listSheets 同过滤条件（surveyId / from / to）。
SELECT COUNT(1)
FROM answer_sheet a
JOIN survey s ON s.id = a.survey_id
JOIN sys_user u ON u.id = a.user_id
WHERE 1 = 1

-- @listSheets
-- DM-13：列表带提交人与耗时（duration_sec 原始秒数，前端格式化），按 submit_time 倒序。
SELECT a.id AS sheet_id,
       a.survey_id,
       s.title AS survey_title,
       a.user_id AS submitter_id,
       u.username AS submitter_name,
       a.submit_time,
       a.duration_sec
FROM answer_sheet a
JOIN survey s ON s.id = a.survey_id
JOIN sys_user u ON u.id = a.user_id
WHERE 1 = 1

-- @findSheetDetail
-- DM-13：单份答卷详情头部（提交人 / 提交时间 / 耗时）。
SELECT a.id AS sheet_id,
       a.survey_id,
       s.title AS survey_title,
       a.user_id AS submitter_id,
       u.username AS submitter_name,
       a.submit_time,
       a.duration_sec
FROM answer_sheet a
JOIN survey s ON s.id = a.survey_id
JOIN sys_user u ON u.id = a.user_id
WHERE a.id = :sheetId

-- @listSheetQuestionsForExport
-- 导出表头：按 sort_order 取题目；含逻辑删除但已有答卷的题（否则历史答案无处还原）。
SELECT q.id, q.survey_id, q.type, q.title, q.is_required, q.sort_order, q.max_choice
FROM question q
WHERE q.survey_id = :surveyId
  AND (q.is_deleted = 0
       OR EXISTS (SELECT 1 FROM answer_detail d
                  JOIN answer_sheet a ON a.id = d.sheet_id
                  WHERE d.question_id = q.id AND a.survey_id = :surveyId))
ORDER BY q.sort_order ASC, q.id ASC

-- @listSheetOptionsForExport
-- 导出选项：按 sort_order；含逻辑删除但被历史答案引用的选项。
SELECT o.id, o.question_id, o.content, o.sort_order
FROM question_option o
WHERE o.question_id IN (:questionIds)
  AND (o.is_deleted = 0
       OR EXISTS (SELECT 1 FROM answer_detail d WHERE d.option_id = o.id))
ORDER BY o.question_id ASC, o.sort_order ASC, o.id ASC
