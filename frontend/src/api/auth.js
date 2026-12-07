// 认证接口封装（方案 §6.1）：/api/auth/register | login | logout | me
import { http } from './http'

export function register(payload) {
  return http.post('/api/auth/register', payload)
}

export function login(payload) {
  return http.post('/api/auth/login', payload)
}

export function logout() {
  return http.post('/api/auth/logout')
}

export function me() {
  return http.get('/api/auth/me', { silent401: true })
}
