-- survey / question / question_option 前台浏览相关 SQL（全部参数化，方案 §1.2、§2.2）
-- 对应需求书 FR-02、FR-03、DM-02、DM-03 与 BR-03、BR-11。

-- @listPublic
-- FR-02/BR-03：前台只出现 status=1 且 is_deleted=0 的问卷；一条 SQL 顺带 LEFT JOIN 判「本人已提交」（DM-02）。
-- uid 为游客哨兵 -1（Constants.GUEST_UID）时 LEFT JOIN 必不命中，submitted 恒为 false。
-- 过滤命中 idx_status(status,is_deleted)；题数用相关子查询，量级小（方案 §1.2 不引 ORM）。
SELECT s.id,
       s.title,
       s.description,
       (SELECT COUNT(1) FROM question q WHERE q.survey_id = s.id AND q.is_deleted = 0) AS question_count,
       a.id AS sheet_id
FROM survey s
LEFT JOIN answer_sheet a ON a.survey_id = s.id AND a.user_id = :uid
WHERE s.status = 1 AND s.is_deleted = 0
ORDER BY s.create_time DESC, s.id DESC
LIMIT :limit OFFSET :offset

-- @countPublic
-- 分页总数：与 listPublic 同一过滤条件，不含已关闭/草稿/已删除。
SELECT COUNT(1) FROM survey WHERE status = 1 AND is_deleted = 0

-- @findPublicById
-- FR-03：详情同样只放行已发布未删除的问卷；查不到即 40401（BR-03，草稿/关闭不可见）。
SELECT id, title, description, status, creator_id, create_time
FROM survey
WHERE id = :id AND status = 1 AND is_deleted = 0

-- @listQuestions
-- FR-03/DM-03：按 sort_order 升序取题目（is_deleted=0，§4.3 逻辑删除的题不再呈现）。
SELECT id, survey_id, type, title, is_required, sort_order, max_choice
FROM question
WHERE survey_id = :surveyId AND is_deleted = 0
ORDER BY sort_order ASC, id ASC

-- @listOptionsByQuestions
-- FR-03：一次取回整卷选项（IN 参数化，避免 N+1），按 sort_order 升序。
SELECT id, question_id, content, sort_order
FROM question_option
WHERE question_id IN (:questionIds) AND is_deleted = 0
ORDER BY question_id ASC, sort_order ASC, id ASC

-- @findSheetId
-- DM-02/DM-03：本人对该问卷的答卷 id，用于「已完成」标记与跳 /result/:sheetId。
SELECT id
FROM answer_sheet
WHERE survey_id = :surveyId AND user_id = :uid
