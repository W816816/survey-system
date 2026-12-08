// 前台问卷浏览接口封装（方案 §6.1）：GET /api/surveys、GET /api/surveys/{id}
// 两个接口都是「可选登录」：游客带不带 Cookie 都能拿到内容（§8.2a）。
import { http } from './http'

export function listSurveys(page = 1, size = 10) {
  return http.get(`/api/surveys?page=${encodeURIComponent(page)}&size=${encodeURIComponent(size)}`)
}

export function surveyDetail(id) {
  return http.get(`/api/surveys/${encodeURIComponent(id)}`)
}

/* ---------------- 第 4 步：答卷提交与回看（DM-04~DM-07、M3） ---------------- */

/**
 * 提交答卷（DM-04~06）：{@code {answers:[{questionId, optionIds[], textValue}], durationSec}}。
 * 校验失败 400/40001 时错误对象带 {@code questionId}（放在 data 字段），页面据此滚动定位。
 */
export function submitAnswers(surveyId, payload) {
  return http.post(`/api/surveys/${encodeURIComponent(surveyId)}/answers`, payload)
}

/** 我的答卷（DM-07）：按 submit_time 倒序，只读。 */
export function listMySheets() {
  return http.get('/api/answers/mine')
}

/** 单份答卷回看（M3）：非本人 404。 */
export function sheetDetail(sheetId) {
  return http.get(`/api/answers/${encodeURIComponent(sheetId)}`)
}
