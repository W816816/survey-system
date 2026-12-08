<script setup>
// 管理端布局（§2.3 公共组件）：侧栏菜单按 role/canPublish 过滤；第 3 步填实内容。
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { isAdmin, logout, session } from '@/stores/session'

const route = useRoute()
const router = useRouter()

const isMyAdmin = computed(() => route.path.startsWith('/my-admin'))

// 菜单按 role / canPublish 严格过滤（§2.3、§4.1、DM-17）：
// 非 ADMIN 绝不展示 /admin/** 菜单，can_publish 用户只见 /my-admin/surveys。
const menus = computed(() => {
  if (isMyAdmin.value || !isAdmin()) {
    return session.canPublish || isAdmin()
      ? [
          { path: '/my-admin/surveys', title: '我的问卷' },
          { path: '/my-admin/sheets', title: '答卷管理' },
        ]
      : []
  }
  return [
    { path: '/admin', title: '管理端首页' },
    { path: '/admin/surveys', title: '问卷管理' },
    { path: '/admin/sheets', title: '答卷管理' },
    { path: '/admin/users', title: '用户管理' },
  ]
})

const activeMenu = computed(() => {
  if (route.path.startsWith('/my-admin/surveys')) return '/my-admin/surveys'
  if (route.path.startsWith('/my-admin/sheets')) return '/my-admin/sheets'
  if (route.path.startsWith('/admin/surveys')) return '/admin/surveys'
  if (route.path.startsWith('/admin/sheets')) return '/admin/sheets'
  if (route.path.startsWith('/admin/users')) return '/admin/users'
  return route.path
})

async function onLogout() {
  try {
    await logout()
    ElMessage.success('已退出登录')
    await router.replace('/login')
  } catch (error) {
    ElMessage.error(error.message || '退出失败')
  }
}
</script>

<template>
  <el-container class="admin-layout">
    <el-aside width="200px">
      <div class="brand">{{ isMyAdmin ? '我的问卷' : '管理端' }}</div>
      <el-menu :default-active="activeMenu" router>
        <el-menu-item v-for="menu in menus" :key="menu.path" :index="menu.path">{{ menu.title }}</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="topbar">
        <span class="who">
          {{ session.role }}<template v-if="session.canPublish"> · 可发布</template>
        </span>
        <el-button v-if="isAdmin() && isMyAdmin" link type="primary" @click="router.push('/admin')">管理端</el-button>
        <el-button link type="primary" @click="router.push('/')">前台</el-button>
        <el-button link @click="onLogout">退出登录</el-button>
      </el-header>
      <el-main>
        <RouterView />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.admin-layout {
  min-height: 100vh;
}

.brand {
  height: 60px;
  line-height: 60px;
  text-align: center;
  font-weight: 600;
}

.topbar {
  display: flex;
  align-items: center;
  gap: 12px;
  justify-content: flex-end;
  border-bottom: 1px solid #ebeef5;
}

.who {
  margin-right: auto;
  color: #606266;
  font-size: 14px;
}
</style>
