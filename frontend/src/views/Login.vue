<script setup>
// 注册与登录页：前端校验提供即时体验，服务端全量校验账号唯一、锁定与禁用状态
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Check, DataAnalysis, DocumentChecked, Lock, User } from '@element-plus/icons-vue'
import * as auth from '@/api/auth'
import BrandLogo from '@/components/BrandLogo.vue'
import { login } from '@/stores/session'
import { PASSWORD_MAX, PASSWORD_MIN, USERNAME_MAX, USERNAME_MIN } from '@/constants'

const route = useRoute()
const router = useRouter()
const mode = ref('login')
const loading = ref(false)
const formRef = ref(null)

const form = reactive({
  username: '',
  password: '',
  password2: '',
})

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: USERNAME_MIN, max: USERNAME_MAX, message: `用户名长度为 ${USERNAME_MIN} 至 ${USERNAME_MAX} 个字符`, trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: PASSWORD_MIN, max: PASSWORD_MAX, message: `密码长度为 ${PASSWORD_MIN} 至 ${PASSWORD_MAX} 位`, trigger: 'blur' },
  ],
  password2: [
    {
      validator: (rule, value, callback) => {
        if (mode.value === 'register' && value !== form.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur',
    },
  ],
}

function switchMode(next) {
  if (mode.value === next) return
  mode.value = next
  formRef.value?.clearValidate()
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    if (mode.value === 'register') {
      await auth.register({ username: form.username, password: form.password })
      ElMessage.success('注册成功，请登录')
      mode.value = 'login'
      form.password2 = ''
      return
    }
    await login({ username: form.username, password: form.password })
    ElMessage.success('欢迎回来')
    const redirect = route.query.redirect
    await router.replace(typeof redirect === 'string' && redirect.startsWith('/') ? redirect : '/')
  } catch (error) {
    ElMessage.error(error.message || '操作失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-layout">
    <!-- 左侧高定品牌展示板 -->
    <section class="auth-hero" aria-hidden="true">
      <div class="hero-glow hero-glow--top" />
      <div class="hero-glow hero-glow--bottom" />
      <div class="hero-grid" />

      <div class="hero-content">
        <div class="hero-brand" @click="router.push('/')">
          <span class="hero-logo-mark">
            <svg viewBox="0 0 28 28" fill="none">
              <rect width="28" height="28" rx="8" fill="#FFFFFF" fill-opacity="0.12" />
              <rect x="0.5" y="0.5" width="27" height="27" rx="7.5" stroke="#FFFFFF" stroke-opacity="0.2" />
              <path d="M8.5 14.2L12.1 17.8L19.8 10.1" stroke="#FFFFFF" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round" />
              <circle cx="20.5" cy="18.5" r="2.2" fill="#818CF8" />
            </svg>
          </span>
          <span class="hero-logo-text">在线问卷平台</span>
        </div>

        <div class="hero-copy">
          <div class="hero-eyebrow">MODERN SURVEY EXPERIENCE</div>
          <h1 class="hero-title">让每一次调研与反馈，<br />都清晰、高效、赏心悦目。</h1>
          <p class="hero-desc">
            从灵活出题、流畅作答到实时结果洞察，提供轻量且可靠的一站式问卷协作体验。
          </p>
        </div>

        <div class="hero-features">
          <div class="feature-item">
            <span class="feature-icon"><el-icon><DocumentChecked /></el-icon></span>
            <div>
              <div class="feature-name">沉浸式作答体验</div>
              <div class="feature-sub">实时进度追踪、卡片化选项与智能漏题定位</div>
            </div>
          </div>
          <div class="feature-item">
            <span class="feature-icon"><el-icon><DataAnalysis /></el-icon></span>
            <div>
              <div class="feature-name">即刻洞察反馈数据</div>
              <div class="feature-sub">选项占比分布、文本原文归档与一键 CSV 导出</div>
            </div>
          </div>
          <div class="feature-item">
            <span class="feature-icon"><el-icon><Check /></el-icon></span>
            <div>
              <div class="feature-name">精细权限与状态守护</div>
              <div class="feature-sub">草稿发布全生命周期管理，保障数据安全可靠</div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 右侧登录/注册表单区 -->
    <section class="auth-panel">
      <div class="auth-panel__top">
        <button type="button" class="back-home" @click="router.push('/')">
          <el-icon><ArrowLeft /></el-icon>
          <span>返回问卷广场</span>
        </button>
      </div>

      <div class="auth-panel__center">
        <div class="auth-card animate-in">
          <div class="mobile-brand">
            <BrandLogo :size="30" />
          </div>

          <div class="auth-header">
            <Transition name="swap-fade" mode="out-in">
              <div :key="mode">
                <h2 class="auth-title">{{ mode === 'login' ? '欢迎回来' : '创建新账号' }}</h2>
                <p class="auth-subtitle">
                  {{ mode === 'login' ? '登录以参与问卷作答、查看历史记录或管理问卷' : '几秒钟完成注册，立即开始体验' }}
                </p>
              </div>
            </Transition>
          </div>

          <!-- 分段式滑动切换 -->
          <div class="segmented" role="tablist" aria-label="登录或注册">
            <div class="segmented-thumb" :class="{ 'is-right': mode === 'register' }" />
            <button
              type="button"
              role="tab"
              :aria-selected="mode === 'login'"
              class="segmented-btn"
              :class="{ 'is-active': mode === 'login' }"
              @click="switchMode('login')"
            >
              账号登录
            </button>
            <button
              type="button"
              role="tab"
              :aria-selected="mode === 'register'"
              class="segmented-btn"
              :class="{ 'is-active': mode === 'register' }"
              @click="switchMode('register')"
            >
              注册账号
            </button>
          </div>

          <el-form
            ref="formRef"
            :model="form"
            :rules="rules"
            label-position="top"
            size="large"
            class="auth-form"
            @submit.prevent="submit"
          >
            <el-form-item label="用户名" prop="username">
              <el-input
                v-model.trim="form.username"
                :maxlength="USERNAME_MAX"
                :prefix-icon="User"
                :placeholder="`请输入 ${USERNAME_MIN}~${USERNAME_MAX} 位用户名`"
                autocomplete="username"
                clearable
              />
            </el-form-item>

            <el-form-item label="密码" prop="password">
              <el-input
                v-model="form.password"
                type="password"
                :maxlength="PASSWORD_MAX"
                :prefix-icon="Lock"
                show-password
                :placeholder="`请输入 ${PASSWORD_MIN}~${PASSWORD_MAX} 位密码`"
                :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
              />
            </el-form-item>

            <!-- CSS Grid 0fr -> 1fr 平滑展开，消除切换登录/注册时的布局跳动 -->
            <div
              class="collapse-field"
              :class="{ 'is-open': mode === 'register' }"
              :aria-hidden="mode !== 'register'"
            >
              <div class="collapse-field__inner">
                <el-form-item label="确认密码" prop="password2">
                  <el-input
                    v-model="form.password2"
                    type="password"
                    :maxlength="PASSWORD_MAX"
                    :prefix-icon="Lock"
                    :disabled="mode !== 'register'"
                    show-password
                    placeholder="请再次输入密码"
                    autocomplete="new-password"
                  />
                </el-form-item>
              </div>
            </div>

            <el-button
              type="primary"
              native-type="submit"
              size="large"
              class="submit-btn"
              :loading="loading"
            >
              {{ mode === 'login' ? '登录' : '完成注册' }}
            </el-button>
          </el-form>

          <p class="security-note">
            <span class="security-dot" />
            为保护账号安全，连续 5 次登录失败将临时锁定 10 分钟
          </p>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.auth-layout {
  min-height: 100vh;
  display: grid;
  grid-template-columns: minmax(420px, 1.05fr) 1fr;
  background: var(--bg-surface);
}

/* 左侧曜石黑品牌展示面 */
.auth-hero {
  position: relative;
  overflow: hidden;
  background: #09090b;
  color: #ffffff;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 56px 52px;
}

.hero-glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(80px);
  pointer-events: none;
}

.hero-glow--top {
  width: 420px;
  height: 420px;
  top: -120px;
  left: -80px;
  background: rgba(79, 70, 229, 0.34);
}

.hero-glow--bottom {
  width: 340px;
  height: 340px;
  right: -90px;
  bottom: -90px;
  background: rgba(99, 102, 241, 0.22);
}

.hero-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(255, 255, 255, 0.04) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.04) 1px, transparent 1px);
  background-size: 36px 36px;
  mask-image: radial-gradient(ellipse 75% 75% at 45% 45%, #000 35%, transparent 100%);
  pointer-events: none;
}

.hero-content {
  position: relative;
  z-index: 1;
  max-width: 460px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 36px;
}

.hero-brand {
  display: inline-flex;
  align-items: center;
  gap: 11px;
  cursor: pointer;
  width: fit-content;
}

.hero-logo-mark {
  width: 32px;
  height: 32px;
  display: inline-flex;
}

.hero-logo-text {
  font-size: 16px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: #ffffff;
}

.hero-eyebrow {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.14em;
  color: #a5b4fc;
  margin-bottom: 14px;
}

.hero-title {
  margin: 0;
  font-size: 32px;
  font-weight: 650;
  line-height: 1.28;
  letter-spacing: -0.03em;
  color: #fafafa;
}

.hero-desc {
  margin: 14px 0 0;
  font-size: 14.5px;
  line-height: 1.65;
  color: rgba(250, 250, 250, 0.68);
}

.hero-features {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.feature-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 14px 16px;
  border-radius: var(--radius-md);
  background: rgba(255, 255, 255, 0.045);
  border: 1px solid rgba(255, 255, 255, 0.085);
  animation: fadeSlideUp 320ms var(--ease-out) both;
}

.feature-item:nth-child(1) { animation-delay: 40ms; }
.feature-item:nth-child(2) { animation-delay: 95ms; }
.feature-item:nth-child(3) { animation-delay: 150ms; }

.feature-icon {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  background: rgba(129, 140, 248, 0.18);
  color: #c7d2fe;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  font-size: 16px;
}

.feature-name {
  font-size: 13.5px;
  font-weight: 600;
  color: #f4f4f5;
}

.feature-sub {
  margin-top: 2px;
  font-size: 12.5px;
  color: rgba(250, 250, 250, 0.56);
}

/* 右侧表单面板 */
.auth-panel {
  display: flex;
  flex-direction: column;
  padding: 24px 32px 40px;
  background: var(--bg-canvas);
}

.auth-panel__top {
  display: flex;
  justify-content: flex-end;
}

.back-home {
  appearance: none;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 12px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--border-default);
  background: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition:
    color 150ms var(--ease-out),
    border-color 150ms var(--ease-out),
    transform 120ms var(--ease-out);
}

.back-home .el-icon {
  transition: transform 160ms var(--ease-out);
}

.back-home:hover {
  color: var(--text-primary);
  border-color: var(--border-strong);
}

.back-home:hover .el-icon {
  transform: translateX(-2px);
}

.back-home:active {
  transform: scale(0.97);
}

.auth-panel__center {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px 0;
}

.auth-card {
  width: 100%;
  max-width: 404px;
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-xl);
  padding: 32px 30px 28px;
  box-shadow: var(--shadow-md);
}

.mobile-brand {
  display: none;
  margin-bottom: 20px;
}

.auth-header {
  margin-bottom: 22px;
}

.auth-title {
  margin: 0;
  font-size: 24px;
  font-weight: 650;
  letter-spacing: -0.025em;
  color: var(--text-primary);
}

.auth-subtitle {
  margin: 6px 0 0;
  font-size: 13.5px;
  color: var(--text-tertiary);
}

/* 滑动分段控制器（苹果弹簧过冲质感） */
.segmented {
  position: relative;
  display: grid;
  grid-template-columns: 1fr 1fr;
  padding: 4px;
  border-radius: var(--radius-md);
  background: rgba(15, 23, 42, 0.055);
  box-shadow: inset 0 1px 2px rgba(15, 23, 42, 0.06);
  margin-bottom: 22px;
}

.segmented-thumb {
  position: absolute;
  top: 4px;
  bottom: 4px;
  left: 4px;
  width: calc(50% - 4px);
  border-radius: 9px;
  background: var(--bg-surface);
  border: 1px solid rgba(15, 23, 42, 0.06);
  box-shadow:
    0 2px 8px -1px rgba(15, 23, 42, 0.1),
    0 1px 2px rgba(15, 23, 42, 0.05);
  transition: transform 380ms cubic-bezier(0.32, 1.32, 0.56, 1);
  will-change: transform;
}

.segmented-thumb.is-right {
  transform: translateX(100%);
}

.segmented-btn {
  position: relative;
  z-index: 1;
  appearance: none;
  border: none;
  background: transparent;
  height: 34px;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--text-tertiary);
  cursor: pointer;
  transition: color 180ms var(--ease-out);
}

.segmented-btn.is-active {
  color: var(--text-primary);
  font-weight: 600;
}

.auth-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.collapse-field {
  display: grid;
  grid-template-rows: 0fr;
  opacity: 0;
  transform: translateY(-4px);
  transition:
    grid-template-rows 240ms var(--ease-out),
    opacity 180ms var(--ease-out),
    transform 220ms var(--ease-out);
}

.collapse-field.is-open {
  grid-template-rows: 1fr;
  opacity: 1;
  transform: translateY(0);
}

.collapse-field__inner {
  overflow: hidden;
  padding: 0 2px;
  margin: 0 -2px;
}

.submit-btn {
  width: 100%;
  height: 44px;
  margin-top: 4px;
  font-size: 14.5px;
  font-weight: 600;
  border-radius: var(--radius-md);
}

.security-note {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 18px 0 0;
  padding-top: 16px;
  border-top: 1px solid var(--border-subtle);
  font-size: 12px;
  color: var(--text-tertiary);
}

.security-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent);
  flex-shrink: 0;
}

@media (max-width: 960px) {
  .auth-layout {
    grid-template-columns: 1fr;
  }
  .auth-hero {
    display: none;
  }
  .mobile-brand {
    display: block;
  }
  .auth-panel {
    padding: 18px 16px 32px;
  }
  .auth-card {
    padding: 26px 22px 24px;
  }
}
</style>
