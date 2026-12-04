// 前台问卷浏览接口封装（方案 §6.1）：GET /api/surveys、GET /api/surveys/{id}
// 两个接口都是「可选登录」：游客带不带 Cookie 都能拿到内容（§8.2a）。
import { http } from './http'

export function listSurveys(page = 1, size = 10) {
  return http.get(`/api/surveys?page=${encodeURIComponent(page)}&size=${encodeURIComponent(size)}`)
}

export function surveyDetail(id) {
  return http.get(`/api/surveys/${encodeURIComponent(id)}`)
}
