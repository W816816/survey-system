// 登录态：方案 §1.5 明确不引 Pinia，一个 reactive 模块足够。
// 权限判定以后端为准（§1.3、§4.1），这里的 role/canPublish 只用于菜单与路由守卫的体验层。
import { reactive, readonly } from 'vue'
import { ROLE_ADMIN } from '@/constants'
import * as auth from '@/api/auth'

const state = reactive({
  loaded: false,
  uid: null,
  role: null,
  canPublish: false,
})

export const session = readonly(state)

function fill(data) {
  state.uid = data && data.uid != null ? Number(data.uid) : null
  state.role = data ? data.role : null
  state.canPublish = Boolean(data && data.canPublish)
  state.loaded = true
}

function clear() {
  state.uid = null
  state.role = null
  state.canPublish = false
  state.loaded = true
}

export const isAdmin = () => state.role === ROLE_ADMIN
export const isLogged = () => state.uid != null

/** 刷新页面时由路由守卫调用一次，从后端恢复登录态（§1.3：接口 401 即未登录）。 */
export async function loadMe() {
  if (state.loaded) return state
  try {
    fill(await auth.me())
  } catch (error) {
    if (error && error.code === 40101) {
      clear()
    } else {
      state.loaded = false
      throw error
    }
  }
  return state
}

export async function login(payload) {
  fill(await auth.login(payload))
  return state
}

export async function logout() {
  try {
    await auth.logout()
  } finally {
    clear()
  }
}
