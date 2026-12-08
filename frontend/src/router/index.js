import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { isAdmin, isLogged, loadMe, session } from '@/stores/session'

// 路由表按方案 §2.3 页面清单一一对应；每条路由都要同步加进后端 PageController 的转发白名单（§2.1）。
const FrontLayout = () => import('@/layout/FrontLayout.vue')
const AdminLayout = () => import('@/layout/AdminLayout.vue')

const routes = [
  { path: '/login', name: 'Login', component: () => import('@/views/Login.vue'), meta: { title: '登录 / 注册' } },
  {
    path: '/',
    component: FrontLayout,
    children: [
      { path: '', name: 'SurveyList', component: () => import('@/views/SurveyList.vue'), meta: { title: '问卷列表' } },
      { path: 'answer/:id', name: 'Answer', component: () => import('@/views/Answer.vue'), meta: { title: '填写问卷', showBack: true } },
      { path: 'result/:sheetId', name: 'Result', component: () => import('@/views/Result.vue'), meta: { title: '提交结果', auth: true, showBack: true } },
      { path: 'my', name: 'MySheets', component: () => import('@/views/MySheets.vue'), meta: { title: '我的答卷', auth: true } },
    ],
  },
  {
    path: '/admin',
    component: AdminLayout,
    meta: { admin: true },
    children: [
      { path: '', name: 'AdminDashboard', component: () => import('@/views/admin/Dashboard.vue'), meta: { title: '管理端首页', admin: true } },
      { path: 'surveys', name: 'AdminSurveys', component: () => import('@/views/admin/SurveyList.vue'), meta: { title: '问卷管理', admin: true } },
      { path: 'surveys/:id', name: 'AdminSurveyEdit', component: () => import('@/views/admin/SurveyEdit.vue'), meta: { title: '编辑问卷', admin: true } },
      { path: 'surveys/:id/questions', name: 'AdminQuestionEdit', component: () => import('@/views/admin/QuestionEdit.vue'), meta: { title: '题目编辑', admin: true } },
      { path: 'sheets', name: 'AdminSheets', component: () => import('@/views/admin/SheetList.vue'), meta: { title: '答卷管理', admin: true } },
      { path: 'sheets/:id', name: 'AdminSheetDetail', component: () => import('@/views/admin/SheetDetail.vue'), meta: { title: '答卷详情', admin: true } },
      { path: 'surveys/:id/stat', name: 'AdminStat', component: () => import('@/views/admin/Stat.vue'), meta: { title: '问卷统计', admin: true } },
      { path: 'users', name: 'AdminUsers', component: () => import('@/views/admin/UserList.vue'), meta: { title: '用户管理', admin: true } },
    ],
  },
  {
    // §4.1：can_publish 用户的入口，复用 admin 组件，前缀区分（BR-13 只约束 /admin/**）
    path: '/my-admin',
    component: AdminLayout,
    meta: { publisher: true },
    children: [
      { path: '', redirect: '/my-admin/surveys' },
      { path: 'surveys', name: 'MyAdminSurveys', component: () => import('@/views/admin/SurveyList.vue'), meta: { title: '我的问卷', publisher: true } },
      { path: 'surveys/:id', name: 'MyAdminSurveyEdit', component: () => import('@/views/admin/SurveyEdit.vue'), meta: { title: '编辑问卷', publisher: true } },
      { path: 'surveys/:id/questions', name: 'MyAdminQuestionEdit', component: () => import('@/views/admin/QuestionEdit.vue'), meta: { title: '题目编辑', publisher: true } },
      { path: 'surveys/:id/stat', name: 'MyAdminStat', component: () => import('@/views/admin/Stat.vue'), meta: { title: '问卷统计', publisher: true } },
      // 第 5 步：/my-admin 也能看自己问卷的答卷并导出 CSV（§4.1 数据范围）
      { path: 'sheets', name: 'MyAdminSheets', component: () => import('@/views/admin/SheetList.vue'), meta: { title: '答卷管理', publisher: true } },
      { path: 'sheets/:id', name: 'MyAdminSheetDetail', component: () => import('@/views/admin/SheetDetail.vue'), meta: { title: '答卷详情', publisher: true } },
    ],
  },
  { path: '/403', name: 'Forbidden', component: () => import('@/views/Error.vue'), meta: { title: '无权限', code: 403 } },
  { path: '/404', name: 'NotFound', component: () => import('@/views/Error.vue'), meta: { title: '页面不存在', code: 404 } },
  { path: '/:pathMatch(.*)*', name: 'CatchAll', component: () => import('@/views/Error.vue'), meta: { title: '页面不存在', code: 404 } },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
})

// 守卫只做体验层（§1.4）：未登录跳登录并带 redirect；已登录但无权跳 /403。真实权限以后端 401/403 为准。
// /answer/:id 不在守卫里拦：游客可浏览已发布问卷（需求书 §2.1），作答接口由后端 401 兜住。
router.beforeEach(async (to) => {
  document.title = to.meta.title ? `${to.meta.title} · 在线问卷平台` : '在线问卷平台'
  const needsSession = Boolean(to.meta.auth || to.meta.admin || to.meta.publisher)
  if (needsSession && !isLogged()) {
    try {
      await loadMe()
    } catch (error) {
      ElMessage.error(error.message || '登录态校验失败')
      return false
    }
  }
  if (!isLogged() && needsSession) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (isLogged() && to.meta.admin && !isAdmin()) {
    return { path: '/403' }
  }
  // /my-admin 需要 ADMIN 或 can_publish（§4.1）；后端仍会按 BR-13 对 /admin/** 出 403
  if (isLogged() && to.meta.publisher && !(isAdmin() || session.canPublish === true)) {
    return { path: '/403' }
  }
  return true
})

export default router
