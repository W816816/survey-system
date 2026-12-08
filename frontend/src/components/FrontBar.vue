<script setup>
// 前台顶栏：游客展示登录入口，登录后按 role / canPublish 展示对应导航入口
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, DocumentChecked, EditPen, Setting, SwitchButton, User } from '@element-plus/icons-vue'
import BrandLogo from '@/components/BrandLogo.vue'
import { isAdmin, isLogged, loadMe, logout, session } from '@/stores/session'

const route = useRoute()
const router = useRouter()

const props = defineProps({
  back: { type: Boolean, default: false },
})

const navItems = computed(() => {
  const items = [{ path: '/', label: '问卷广场' }]
  if (isLogged()) {
    items.push({ path: '/my', label: '我的答卷' })
  }
  return items
})

const navRefs = ref([])
const navPill = ref({ left: 0, width: 0, visible: false, animated: false })

function syncNavPill(animate = true) {
  nextTick(() => {
    const activeIdx = navItems.value.findIndex((item) => item.path === route.path)
    const el = navRefs.value[activeIdx]
    if (activeIdx < 0 || !el) {
      navPill.value = { ...navPill.value, visible: false }
      return
    }
    const target = { left: el.offsetLeft, width: el.offsetWidth }
    const shouldAnimate = animate && navPill.value.visible
    navPill.value = { ...target, visible: true, animated: shouldAnimate }
  })
}

function handleResize() {
  syncNavPill(false)
}

const roleLabel = computed(() => {
  if (isAdmin()) return '管理员'
  if (session.canPublish) return '发布者'
  return '已登录用户'
})

const avatarText = computed(() => {
  if (isAdmin()) return 'A'
  if (session.canPublish) return 'P'
  return 'U'
})

watch([() => route.path, () => navItems.value.length], () => syncNavPill(true))

onMounted(async () => {
  window.addEventListener('resize', handleResize, { passive: true })
  syncNavPill(false)
  if (!session.loaded) {
    await loadMe().catch(() => {})
    syncNavPill(false)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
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

function onAccountCommand(cmd) {
  if (cmd === 'my') router.push('/my')
  else if (cmd === 'admin') router.push('/admin')
  else if (cmd === 'my-admin') router.push('/my-admin/surveys')
  else if (cmd === 'logout') onLogout()
}
</script>

<template>
  <header class="front-bar">
    <div class="front-bar__inner">
      <div class="front-bar__left">
        <button type="button" class="brand-btn" @click="router.push('/')" aria-label="返回首页">
          <BrandLogo />
        </button>
        <Transition name="back-pill-fade">
          <button
            v-if="props.back"
            type="button"
            class="back-pill"
            @click="router.push('/')"
          >
            <el-icon><ArrowLeft /></el-icon>
            <span>返回列表</span>
          </button>
        </Transition>
      </div>

      <nav class="front-bar__nav" aria-label="主导航">
        <!-- 苹果风格滑动选中框主导航胶囊 -->
        <div class="nav-pill-group">
          <span
            v-if="navPill.visible"
            class="nav-pill-thumb"
            :class="{ 'is-animated': navPill.animated }"
            aria-hidden="true"
            :style="{
              width: `${navPill.width}px`,
              transform: `translate3d(${navPill.left}px, 0, 0)`,
            }"
          />
          <button
            v-for="(item, idx) in navItems"
            :key="item.path"
            :ref="(el) => { if (el) navRefs[idx] = el }"
            type="button"
            class="nav-link"
            :class="{ 'is-active': route.path === item.path }"
            @click="router.push(item.path)"
          >
            {{ item.label }}
          </button>
        </div>

        <template v-if="isLogged()">
          <button
            v-if="isAdmin()"
            type="button"
            class="workspace-btn"
            @click="router.push('/admin')"
          >
            <el-icon><Setting /></el-icon>
            <span>管理控制台</span>
          </button>

          <button
            v-else-if="session.canPublish"
            type="button"
            class="workspace-btn"
            @click="router.push('/my-admin/surveys')"
          >
            <el-icon><EditPen /></el-icon>
            <span>问卷创作台</span>
          </button>

          <el-dropdown trigger="click" placement="bottom-end" @command="onAccountCommand">
            <button type="button" class="account-chip" aria-label="账号菜单">
              <span class="account-avatar">{{ avatarText }}</span>
              <span class="account-meta">
                <span class="account-role">{{ roleLabel }}</span>
              </span>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <div class="dropdown-head">
                  <div class="dropdown-role">{{ roleLabel }}</div>
                  <div class="dropdown-id mono">ID #{{ session.uid }}</div>
                </div>
                <el-dropdown-item command="my" :icon="DocumentChecked">我的答卷</el-dropdown-item>
                <el-dropdown-item v-if="isAdmin()" command="admin" :icon="Setting">进入管理控制台</el-dropdown-item>
                <el-dropdown-item v-else-if="session.canPublish" command="my-admin" :icon="EditPen">管理我的问卷</el-dropdown-item>
                <el-dropdown-item divided command="logout" :icon="SwitchButton">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>

        <el-button
          v-else
          type="primary"
          size="default"
          class="login-btn"
          @click="router.push('/login')"
        >
          <el-icon style="margin-right: 4px"><User /></el-icon>
          登录 / 注册
        </el-button>
      </nav>
    </div>
  </header>
</template>

<style scoped>
.front-bar {
  position: sticky;
  top: 0;
  z-index: 40;
  height: var(--topbar-height);
  background: rgba(255, 255, 255, 0.82);
  backdrop-filter: saturate(180%) blur(14px);
  -webkit-backdrop-filter: saturate(180%) blur(14px);
  border-bottom: 1px solid var(--border-subtle);
}

.front-bar__inner {
  max-width: var(--front-max-width);
  height: 100%;
  margin: 0 auto;
  padding: 0 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.front-bar__left {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}

.brand-btn {
  appearance: none;
  border: none;
  background: transparent;
  padding: 4px 2px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  transition: transform 140ms var(--ease-out);
}

.brand-btn:active {
  transform: scale(0.97);
}

.back-pill {
  appearance: none;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 30px;
  padding: 0 11px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--border-default);
  background: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  transition:
    color 160ms var(--ease-out),
    border-color 160ms var(--ease-out),
    background-color 160ms var(--ease-out),
    transform 120ms var(--ease-out);
}

.back-pill .el-icon {
  transition: transform 160ms var(--ease-out);
}

.back-pill:hover {
  color: var(--text-primary);
  border-color: var(--border-strong);
  background: var(--bg-subtle);
}

.back-pill:hover .el-icon {
  transform: translateX(-2px);
}

.back-pill:active {
  transform: scale(0.96);
}

.back-pill-fade-enter-active,
.back-pill-fade-leave-active {
  transition: opacity 180ms var(--ease-out), transform 180ms var(--ease-out);
}

.back-pill-fade-enter-from,
.back-pill-fade-leave-to {
  opacity: 0;
  transform: translateX(-6px);
}

.front-bar__nav {
  display: flex;
  align-items: center;
  gap: 8px;
}

.nav-pill-group {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 3px;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.055);
  box-shadow: inset 0 1px 2px rgba(15, 23, 42, 0.05);
}

.nav-pill-thumb {
  position: absolute;
  top: 3px;
  bottom: 3px;
  left: 0;
  border-radius: 7.5px;
  background: #ffffff;
  border: 1px solid rgba(15, 23, 42, 0.06);
  box-shadow:
    0 2px 8px -1px rgba(15, 23, 42, 0.1),
    0 1px 2px rgba(15, 23, 42, 0.05);
  pointer-events: none;
  z-index: 0;
  will-change: transform, width;
}

.nav-pill-thumb.is-animated {
  transition:
    transform 380ms cubic-bezier(0.32, 1.32, 0.56, 1),
    width 360ms cubic-bezier(0.32, 1.24, 0.56, 1);
}

.nav-link {
  position: relative;
  z-index: 1;
  appearance: none;
  border: none;
  background: transparent;
  height: 30px;
  padding: 0 13px;
  border-radius: 7.5px;
  color: var(--text-secondary);
  font-size: 13.5px;
  font-weight: 500;
  cursor: pointer;
  transition:
    color 180ms var(--ease-out),
    transform 120ms var(--ease-out);
}

.nav-link:hover:not(.is-active) {
  color: var(--text-primary);
}

.nav-link:active {
  transform: scale(0.96);
}

.nav-link.is-active {
  color: var(--text-primary);
  font-weight: 620;
}

.workspace-btn {
  appearance: none;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 12px;
  margin-left: 4px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--accent-border);
  background: var(--accent-soft);
  color: var(--accent-text);
  font-size: 13px;
  font-weight: 550;
  cursor: pointer;
  transition:
    background-color 160ms var(--ease-out),
    border-color 160ms var(--ease-out),
    transform 120ms var(--ease-out);
}

.workspace-btn:hover {
  background: var(--accent-soft-hover);
  border-color: var(--accent);
}

.workspace-btn:active {
  transform: scale(0.97);
}

.account-chip {
  appearance: none;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 34px;
  padding: 3px 10px 3px 4px;
  margin-left: 4px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--border-default);
  background: var(--bg-surface);
  cursor: pointer;
  transition:
    border-color 150ms var(--ease-out),
    background-color 150ms var(--ease-out),
    transform 120ms var(--ease-out);
}

.account-chip:hover {
  border-color: var(--border-strong);
  background: var(--bg-subtle);
}

.account-chip:active {
  transform: scale(0.97);
}

.account-avatar {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: var(--ink);
  color: #ffffff;
  font-size: 12px;
  font-weight: 650;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.account-role {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary);
}

.dropdown-head {
  padding: 8px 14px 10px;
  border-bottom: 1px solid var(--border-subtle);
  margin-bottom: 4px;
}

.dropdown-role {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.dropdown-id {
  font-size: 11.5px;
  color: var(--text-tertiary);
  margin-top: 2px;
}

.login-btn {
  margin-left: 6px;
  height: 34px;
  padding: 0 14px;
  border-radius: var(--radius-pill);
}

@media (max-width: 640px) {
  .front-bar__inner {
    padding: 0 14px;
  }
  .account-meta,
  .back-pill span {
    display: none;
  }
  .account-chip {
    padding: 3px;
  }
  .workspace-btn span {
    display: none;
  }
}
</style>
