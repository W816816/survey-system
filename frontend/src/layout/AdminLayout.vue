<script setup>
// 管理端工作台布局（Linear / Twenty 风格）：侧栏菜单按 role / canPublish 严格过滤
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Document,
  Files,
  HomeFilled,
  Menu as MenuIcon,
  Odometer,
  Setting,
  SwitchButton,
  User,
} from '@element-plus/icons-vue'
import BrandLogo from '@/components/BrandLogo.vue'
import { isAdmin, logout, session } from '@/stores/session'

const route = useRoute()
const router = useRouter()
const mobileMenuOpen = ref(false)
const hoveredIndex = ref(-1)

const isMyAdmin = computed(() => route.path.startsWith('/my-admin'))

// 菜单按 role / canPublish 严格过滤：非 ADMIN 绝不展示 /admin/** 菜单
const menus = computed(() => {
  if (isMyAdmin.value || !isAdmin()) {
    return session.canPublish || isAdmin()
      ? [
          { path: '/my-admin/surveys', title: '我的问卷', icon: Document },
          { path: '/my-admin/sheets', title: '答卷管理', icon: Files },
        ]
      : []
  }
  return [
    { path: '/admin', title: '数据概览', icon: Odometer },
    { path: '/admin/surveys', title: '问卷管理', icon: Document },
    { path: '/admin/sheets', title: '答卷管理', icon: Files },
    { path: '/admin/users', title: '用户管理', icon: User },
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

const activeMenuIndex = computed(() => menus.value.findIndex((m) => m.path === activeMenu.value))

const pageTitle = computed(() => route.meta.title || (isMyAdmin.value ? '我的问卷' : '管理控制台'))

const roleLabel = computed(() => {
  if (isAdmin()) return '系统管理员'
  if (session.canPublish) return '问卷发布者'
  return '普通成员'
})

const avatarLetter = computed(() => (isAdmin() ? 'A' : session.canPublish ? 'P' : 'U'))

function navigate(path) {
  mobileMenuOpen.value = false
  router.push(path)
}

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
  <div class="workspace-shell">
    <!-- 移动端遮罩（同步淡入淡出） -->
    <Transition name="backdrop-fade">
      <div
        v-if="mobileMenuOpen"
        class="sidebar-backdrop"
        @click="mobileMenuOpen = false"
      />
    </Transition>

    <!-- 左侧精简侧边栏 -->
    <aside class="workspace-sidebar" :class="{ 'is-open': mobileMenuOpen }">
      <div class="sidebar-brand" @click="navigate(isMyAdmin ? '/my-admin/surveys' : '/admin')">
        <BrandLogo
          :size="28"
          label="在线问卷"
          :sub="isMyAdmin ? '创作工作台' : '管理控制台'"
        />
      </div>

      <div class="sidebar-section-label">工作空间</div>
      <nav
        class="sidebar-nav"
        aria-label="后台导航"
        @mouseleave="hoveredIndex = -1"
      >
        <!-- 悬停跟手微光框 -->
        <div
          class="sidebar-hover-pill"
          :class="{ 'is-visible': hoveredIndex >= 0 && hoveredIndex !== activeMenuIndex }"
          aria-hidden="true"
          :style="{ transform: `translate3d(0, ${Math.max(0, hoveredIndex) * 44}px, 0)` }"
        />
        <!-- 苹果弹簧立体滑动选中框 -->
        <div
          v-if="activeMenuIndex >= 0"
          class="sidebar-indicator"
          aria-hidden="true"
          :style="{ transform: `translate3d(0, ${activeMenuIndex * 44}px, 0)` }"
        />
        <button
          v-for="(menu, idx) in menus"
          :key="menu.path"
          type="button"
          class="sidebar-item"
          :class="{ 'is-active': activeMenu === menu.path }"
          @mouseenter="hoveredIndex = idx"
          @focus="hoveredIndex = idx"
          @click="navigate(menu.path)"
        >
          <el-icon class="sidebar-item__icon"><component :is="menu.icon" /></el-icon>
          <span>{{ menu.title }}</span>
        </button>
      </nav>

      <div class="sidebar-spacer" />

      <div class="sidebar-quick">
        <button
          v-if="isAdmin() && isMyAdmin"
          type="button"
          class="sidebar-item sidebar-item--muted"
          @click="navigate('/admin')"
        >
          <el-icon class="sidebar-item__icon"><Setting /></el-icon>
          <span>切换到管理控制台</span>
        </button>
        <button
          type="button"
          class="sidebar-item sidebar-item--muted"
          @click="navigate('/')"
        >
          <el-icon class="sidebar-item__icon"><HomeFilled /></el-icon>
          <span>前往问卷广场</span>
        </button>
      </div>

      <div class="sidebar-footer">
        <div class="user-card">
          <div class="user-avatar">{{ avatarLetter }}</div>
          <div class="user-info">
            <div class="user-role">{{ roleLabel }}</div>
            <div class="user-sub">
              <span class="mono">ID #{{ session.uid }}</span>
              <span v-if="session.canPublish" class="publish-dot">可发布</span>
            </div>
          </div>
          <el-tooltip content="退出登录" placement="top">
            <button type="button" class="logout-icon-btn" @click="onLogout" aria-label="退出登录">
              <el-icon><SwitchButton /></el-icon>
            </button>
          </el-tooltip>
        </div>
      </div>
    </aside>

    <!-- 右侧主视区 -->
    <div class="workspace-main">
      <header class="workspace-topbar">
        <div class="topbar-left">
          <button
            type="button"
            class="mobile-toggle"
            aria-label="展开菜单"
            @click="mobileMenuOpen = !mobileMenuOpen"
          >
            <el-icon><MenuIcon /></el-icon>
          </button>
          <div class="breadcrumb">
            <span class="breadcrumb-root">{{ isMyAdmin ? '创作工作台' : '管理控制台' }}</span>
            <span class="breadcrumb-sep">/</span>
            <Transition name="swap-fade" mode="out-in">
              <span :key="pageTitle" class="breadcrumb-current">{{ pageTitle }}</span>
            </Transition>
          </div>
        </div>

        <div class="topbar-right">
          <el-button size="small" @click="navigate('/')">
            <el-icon style="margin-right: 4px"><HomeFilled /></el-icon>
            访问前台
          </el-button>
        </div>
      </header>

      <main class="workspace-content">
        <div class="workspace-container">
          <RouterView v-slot="{ Component }">
            <Transition name="page-fade" mode="out-in">
              <component :is="Component" />
            </Transition>
          </RouterView>
        </div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.workspace-shell {
  min-height: 100vh;
  display: flex;
  background: var(--bg-canvas);
}

.workspace-sidebar {
  position: sticky;
  top: 0;
  height: 100vh;
  width: var(--sidebar-width);
  flex-shrink: 0;
  background: var(--bg-surface);
  border-right: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  padding: 0 12px 14px;
  z-index: 30;
}

.sidebar-brand {
  height: var(--topbar-height);
  display: flex;
  align-items: center;
  padding: 0 8px;
  cursor: pointer;
  border-bottom: 1px solid var(--border-subtle);
  margin: 0 -12px 14px;
  padding-left: 18px;
}

.sidebar-section-label {
  padding: 0 10px 8px;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: var(--text-muted);
}

.sidebar-nav,
.sidebar-quick {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.sidebar-hover-pill {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 40px;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.045);
  pointer-events: none;
  z-index: 0;
  opacity: 0;
  transition:
    transform 260ms cubic-bezier(0.22, 1, 0.36, 1),
    opacity 160ms var(--ease-out);
  will-change: transform, opacity;
}

.sidebar-hover-pill.is-visible {
  opacity: 1;
}

.sidebar-indicator {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 40px;
  border-radius: 10px;
  background: linear-gradient(135deg, #ffffff 0%, #eef2ff 100%);
  border: 1px solid var(--accent-border);
  box-shadow:
    0 4px 14px -4px rgba(79, 70, 229, 0.22),
    0 1px 3px rgba(15, 23, 42, 0.06);
  pointer-events: none;
  z-index: 1;
  transition: transform 400ms cubic-bezier(0.32, 1.28, 0.56, 1);
  will-change: transform;
}

.sidebar-indicator::before {
  content: '';
  position: absolute;
  left: 4px;
  top: 9px;
  bottom: 9px;
  width: 3.5px;
  border-radius: 999px;
  background: var(--accent);
  box-shadow: 0 0 8px rgba(79, 70, 229, 0.45);
}

.sidebar-item {
  position: relative;
  z-index: 2;
  appearance: none;
  border: none;
  background: transparent;
  width: 100%;
  height: 40px;
  padding: 0 14px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--text-secondary);
  font-size: 13.5px;
  font-weight: 500;
  cursor: pointer;
  text-align: left;
  transition:
    color 180ms var(--ease-out),
    transform 140ms var(--ease-out);
}

.sidebar-item__icon {
  font-size: 16px;
  color: var(--text-tertiary);
  transition:
    color 180ms var(--ease-out),
    transform 260ms cubic-bezier(0.32, 1.35, 0.56, 1);
}

.sidebar-quick .sidebar-item:hover {
  background: var(--bg-subtle);
  color: var(--text-primary);
}

.sidebar-item:hover:not(.is-active) {
  color: var(--text-primary);
}

.sidebar-item:hover .sidebar-item__icon {
  color: var(--text-primary);
}

.sidebar-item:active {
  transform: scale(0.97);
}

.sidebar-item.is-active {
  color: var(--accent-text);
  font-weight: 640;
}

.sidebar-item.is-active .sidebar-item__icon {
  color: var(--accent);
  transform: scale(1.1);
}

.sidebar-item--muted {
  font-size: 13px;
  color: var(--text-tertiary);
}

.sidebar-spacer {
  flex: 1;
}

.sidebar-quick {
  padding-top: 10px;
  margin-bottom: 10px;
  border-top: 1px solid var(--border-subtle);
}

.sidebar-footer {
  padding-top: 6px;
}

.user-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px;
  border-radius: var(--radius-md);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
}

.user-avatar {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  background: var(--ink);
  color: #ffffff;
  font-size: 13px;
  font-weight: 650;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.user-info {
  flex: 1;
  min-width: 0;
}

.user-role {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  line-height: 1.25;
}

.user-sub {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-tertiary);
}

.publish-dot {
  color: var(--success-text);
  background: var(--success-soft);
  padding: 0 6px;
  border-radius: 999px;
  font-weight: 500;
}

.logout-icon-btn {
  appearance: none;
  border: none;
  background: transparent;
  width: 28px;
  height: 28px;
  border-radius: var(--radius-xs);
  color: var(--text-tertiary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background-color 140ms var(--ease-out), color 140ms var(--ease-out);
}

.logout-icon-btn:hover {
  background: var(--danger-soft);
  color: var(--danger);
}

.workspace-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.workspace-topbar {
  position: sticky;
  top: 0;
  z-index: 20;
  height: var(--topbar-height);
  padding: 0 28px;
  background: rgba(248, 250, 252, 0.84);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--border-subtle);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.mobile-toggle {
  display: none;
  appearance: none;
  border: 1px solid var(--border-default);
  background: var(--bg-surface);
  width: 34px;
  height: 34px;
  border-radius: var(--radius-sm);
  align-items: center;
  justify-content: center;
  cursor: pointer;
  color: var(--text-primary);
}

.breadcrumb {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
}

.breadcrumb-root {
  color: var(--text-tertiary);
  font-weight: 500;
}

.breadcrumb-sep {
  color: var(--text-muted);
}

.breadcrumb-current {
  color: var(--text-primary);
  font-weight: 600;
}

.workspace-content {
  flex: 1;
  padding: 24px 28px 40px;
}

.workspace-container {
  max-width: 1180px;
  margin: 0 auto;
  width: 100%;
}

.sidebar-backdrop {
  display: none;
}

@media (max-width: 900px) {
  .workspace-sidebar {
    position: fixed;
    left: 0;
    top: 0;
    transform: translateX(-100%);
    transition: transform 280ms var(--ease-drawer);
    box-shadow: var(--shadow-lg);
  }
  .workspace-sidebar.is-open {
    transform: translateX(0);
  }
  .sidebar-backdrop {
    display: block;
    position: fixed;
    inset: 0;
    background: rgba(15, 23, 42, 0.32);
    backdrop-filter: blur(2px);
    z-index: 25;
  }
  .mobile-toggle {
    display: inline-flex;
  }
  .workspace-topbar {
    padding: 0 16px;
  }
  .workspace-content {
    padding: 18px 16px 32px;
  }
}
</style>
