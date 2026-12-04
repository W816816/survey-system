// 前端常量集中定义（方案 §2.2 可维护性要求）
export const API_PREFIX = ''

export const ROLE_ADMIN = 'ADMIN'
export const ROLE_USER = 'USER'

// 与后端 §4.6 保持一致：用户名 3~50（BR-01），密码长度 8~32（§4.6）
export const USERNAME_MIN = 3
export const USERNAME_MAX = 50
export const PASSWORD_MIN = 8
export const PASSWORD_MAX = 32
