// 管理端接口封装（方案 §6.2 第 3 步：问卷管理与题目编辑）。
//
// 两个前缀共用同一套 handler，只是数据范围不同（§4.1）：
//   /api/admin     → ADMIN，可看全部问卷
//   /api/my-admin  → can_publish 用户，只能操作自己创建的问卷
// 因此这里所有函数第一个参数都是 scope（'admin' | 'my'），页面按当前路由前缀传值，
// 越权一律以后端 401/403/40401 为准（§1.3 唯一口径）。
import { http } from './http'

const base = (scope) => (scope === 'my' ? '/api/my-admin' : '/api/admin')

const q = (value) => encodeURIComponent(value == null ? '' : value)

/* ---------------- 问卷（FR-07~FR-09、DM-08~DM-10） ---------------- */

export function listSurveys(scope, { status, keyword, page = 1, size = 10 } = {}) {
  const params = new URLSearchParams()
  if (status !== undefined && status !== null && status !== '') params.set('status', status)
  if (keyword) params.set('keyword', keyword)
  params.set('page', page)
  params.set('size', size)
  return http.get(`${base(scope)}/surveys?${params.toString()}`)
}

export function createSurvey(scope, form) {
  return http.post(`${base(scope)}/surveys`, form)
}

export function surveyDetail(scope, id) {
  return http.get(`${base(scope)}/surveys/${q(id)}`)
}

export function updateSurvey(scope, id, form) {
  return http.put(`${base(scope)}/surveys/${q(id)}`, form)
}

/** FR-09：删除问卷（逻辑删除，历史答卷保留）。 */
export function deleteSurvey(scope, id) {
  return http.del(`${base(scope)}/surveys/${q(id)}`)
}

/** DM-09：发布前服务端校验，不通过返回 40902 且状态保持草稿。 */
export function publishSurvey(scope, id) {
  return http.post(`${base(scope)}/surveys/${q(id)}/publish`)
}

export function closeSurvey(scope, id) {
  return http.post(`${base(scope)}/surveys/${q(id)}/close`)
}

/** DM-10：已关闭可回到已发布（2→1）。 */
export function reopenSurvey(scope, id) {
  return http.post(`${base(scope)}/surveys/${q(id)}/reopen`)
}

/* ---------------- 统计（FR-16、BR-12、DM-15） ---------------- */

/** DM-15：按题统计人数与占比（多选分母=答卷数）、填空题原文列表。 */
export function surveyStat(scope, id) {
  return http.get(`${base(scope)}/surveys/${q(id)}/stat`)
}

/* ---------------- 题目（FR-10~FR-12、DM-11~DM-12） ---------------- */

export function listQuestions(scope, surveyId) {
  return http.get(`${base(scope)}/surveys/${q(surveyId)}/questions`)
}

/** DM-11：批量新增，单事务——一条不合法整批回滚。返回 {ids,count} */
export function batchAddQuestions(scope, surveyId, forms) {
  return http.post(`${base(scope)}/surveys/${q(surveyId)}/questions/batch`, forms)
}

/** DM-12：改题干/必填/上限；有答卷时题型不可改（后端 40001）。返回改后的题目列表。 */
export function updateQuestion(scope, id, form) {
  return http.put(`${base(scope)}/questions/${q(id)}`, form)
}

/** §4.3：有答卷 → 逻辑删除，无答卷 → 物理删除。返回 {softDeleted} */
export function deleteQuestion(scope, id) {
  return http.del(`${base(scope)}/questions/${q(id)}`)
}

/** FR-11/DM-11：上移下移，服务端整批重排为 1..N。dir = 'up' | 'down' */
export function moveQuestion(scope, id, dir) {
  return http.post(`${base(scope)}/questions/${q(id)}/move?dir=${q(dir)}`)
}

/* ---------------- 选项（FR-08） ---------------- */

export function addOption(scope, questionId, content) {
  return http.post(`${base(scope)}/questions/${q(questionId)}/options`, { content })
}

export function updateOption(scope, optionId, content) {
  return http.put(`${base(scope)}/options/${q(optionId)}`, { content })
}

export function deleteOption(scope, optionId) {
  return http.del(`${base(scope)}/options/${q(optionId)}`)
}

/* ---------------- 用户管理（FR-17、DM-16；仅 ADMIN 可调用） ---------------- */

export function listUsers({ keyword, role, status, page = 1, size = 10 } = {}) {
  const params = new URLSearchParams()
  if (keyword) params.set('keyword', keyword)
  if (role) params.set('role', role)
  if (status !== undefined && status !== null && status !== '') params.set('status', status)
  params.set('page', page)
  params.set('size', size)
  return http.get(`/api/admin/users?${params.toString()}`)
}

export function createUser(form) {
  return http.post('/api/admin/users', form)
}

export function updateUserStatus(id, status) {
  return http.put(`/api/admin/users/${q(id)}/status`, { status })
}

export function resetUserPassword(id, password) {
  return http.put(`/api/admin/users/${q(id)}/reset-password`, { password })
}

export function updateUserCanPublish(id, canPublish) {
  return http.put(`/api/admin/users/${q(id)}/can-publish`, { canPublish })
}

/* ---------------- 答卷查看与导出（FR-13、FR-15；DM-13、DM-14） ---------------- */

/** DM-13：答卷列表，可按问卷与提交日期（含当日）筛选。 */
export function listSheets(scope, { surveyId, from, to, page = 1, size = 10 } = {}) {
  const params = new URLSearchParams()
  if (surveyId !== undefined && surveyId !== null && surveyId !== '') params.set('surveyId', surveyId)
  if (from) params.set('from', from)
  if (to) params.set('to', to)
  params.set('page', page)
  params.set('size', size)
  return http.get(`${base(scope)}/sheets?${params.toString()}`)
}

/** DM-13：答卷详情（按题目/选项 sort_order 还原文案）。 */
export function adminSheetDetail(scope, id) {
  return http.get(`${base(scope)}/sheets/${q(id)}`)
}

/**
 * DM-14：CSV 下载地址。用浏览器直连下载而不是 fetch——导出是附件，
 * 后端已按 RFC 5987 给好中文文件名，直连最省事。
 */
export function exportCsvUrl(scope, surveyId) {
  return `${base(scope)}/surveys/${q(surveyId)}/export`
}
