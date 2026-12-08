// 统一 fetch 封装（技术方案 §1.4：不引 axios；带 same-origin Cookie，会话走 JSESSIONID）
// 后端一律返回 {code,msg,data}（§6.3）：code !== 0 抛错；401 跳登录并带 redirect 回跳。
import { API_PREFIX } from '@/constants'

export class ApiError extends Error {
  constructor(code, msg, httpStatus, data) {
    super(msg || '请求失败')
    this.code = code
    this.httpStatus = httpStatus
    // DM-04：校验失败的 data 是出错题的 questionId，页面据此滚动定位
    this.data = data
  }
}

function currentRedirect() {
  const route = window.location.pathname + window.location.search
  return encodeURIComponent(route)
}

async function request(method, url, body, { silent401 = false } = {}) {
  const options = {
    method,
    credentials: 'same-origin',
    headers: { Accept: 'application/json' },
  }
  if (body !== undefined) {
    options.headers['Content-Type'] = 'application/json;charset=UTF-8'
    options.body = JSON.stringify(body)
  }

  let response
  try {
    response = await fetch(API_PREFIX + url, options)
  } catch (error) {
    throw new ApiError(-1, '网络异常，请确认后端已启动（8080）', 0)
  }

  let payload = null
  const text = await response.text()
  if (text) {
    try {
      payload = JSON.parse(text)
    } catch (error) {
      payload = null
    }
  }

  if (response.status === 401) {
    // §1.3 唯一口径：接口 401 → 前端跳登录并回跳（页面层不做 302）；
    // silent401 仅用于 /api/auth/me 静默探测登录态，由路由守卫决定是否跳登录。
    if (!silent401 && !window.location.pathname.startsWith('/login')) {
      const redirect = currentRedirect()
      window.location.assign('/login?redirect=' + redirect)
    }
    throw new ApiError(40101, (payload && payload.msg) || '未登录', 401)
  }

  if (!payload || typeof payload.code !== 'number') {
    throw new ApiError(50000, '响应格式错误', response.status)
  }
  if (payload.code !== 0) {
    throw new ApiError(payload.code, payload.msg, response.status, payload.data)
  }
  return payload.data
}

export const http = {
  get: (url, opts) => request('GET', url, undefined, opts),
  post: (url, body, opts) => request('POST', url, body ?? {}, opts),
  put: (url, body, opts) => request('PUT', url, body ?? {}, opts),
  del: (url, opts) => request('DELETE', url, undefined, opts),
}
