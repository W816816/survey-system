<script setup>
// 沉浸式答题页（Formbricks 风格）：
// 完整保留原业务口径：按 sort_order 渲染单选/多选/填空，多选达上限置灰，已提交自动跳转结果页，
// 游客可浏览并引导登录回跳，提交前做预校验并按 questionId 平滑滚动定位首错。
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Check, Clock, Document, Lock, WarningFilled } from '@element-plus/icons-vue'
import { submitAnswers, surveyDetail } from '@/api/survey'
import SkeletonBlock from '@/components/SkeletonBlock.vue'
import { useCountUp } from '@/composables/useCountUp'
import { isLogged } from '@/stores/session'
import { optionLabel, Q_TYPE_LABEL, Q_TYPE_MULTI, Q_TYPE_SINGLE, Q_TYPE_TEXT, TEXT_ANSWER_MAX } from '@/constants'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const detail = ref(null)
const submitTip = ref('')
const submitting = ref(false)
const answers = reactive({})
const activeQuestionId = ref(null)
let startedAt = 0
let spyObserver = null

const surveyId = computed(() => route.params.id)
const questions = computed(() => detail.value?.questions || [])

function isQuestionAnswered(question) {
  const val = answers[question.id]
  if (question.type === Q_TYPE_MULTI) return Array.isArray(val) && val.length > 0
  if (question.type === Q_TYPE_TEXT) return Boolean(String(val || '').trim())
  return val !== '' && val != null
}

const answeredCount = computed(() => questions.value.filter(isQuestionAnswered).length)
const progressPercent = computed(() => {
  if (questions.value.length === 0) return 0
  return Math.round((answeredCount.value / questions.value.length) * 100)
})
const animatedPercent = useCountUp(progressPercent, { duration: 240 })
const requiredRemaining = computed(
  () => questions.value.filter((q) => q.required && !isQuestionAnswered(q)).length,
)

const submitStatusKey = computed(() => {
  if (submitTip.value) return `err:${submitTip.value}`
  if (!isLogged()) return 'guest'
  if (requiredRemaining.value > 0) return `rem:${requiredRemaining.value}`
  return 'ready'
})

function setupScrollSpy() {
  if (spyObserver) {
    spyObserver.disconnect()
    spyObserver = null
  }
  if (typeof IntersectionObserver === 'undefined') return
  const cards = document.querySelectorAll('.question-card[data-question-id]')
  if (cards.length === 0) return
  activeQuestionId.value = questions.value[0]?.id ?? null
  spyObserver = new IntersectionObserver(
    (entries) => {
      const visible = entries
        .filter((entry) => entry.isIntersecting)
        .sort((a, b) => a.boundingClientRect.top - b.boundingClientRect.top)
      if (visible.length > 0) {
        const id = Number(visible[0].target.getAttribute('data-question-id'))
        if (Number.isFinite(id)) activeQuestionId.value = id
      }
    },
    { rootMargin: '-22% 0px -55% 0px', threshold: 0.05 },
  )
  cards.forEach((card) => spyObserver.observe(card))
}

onBeforeUnmount(() => {
  if (spyObserver) {
    spyObserver.disconnect()
    spyObserver = null
  }
})

async function load() {
  loading.value = true
  try {
    const data = await surveyDetail(surveyId.value)
    if (data.submitted && data.sheetId) {
      ElMessage.info('你已提交过本问卷，正在打开结果')
      await router.replace(`/result/${data.sheetId}`)
      return
    }
    detail.value = data
    for (const question of data.questions || []) {
      answers[question.id] = question.type === Q_TYPE_MULTI ? [] : ''
    }
    startedAt = Date.now()
    await nextTick()
    setupScrollSpy()
  } catch (error) {
    ElMessage.error(error.message || '加载问卷失败')
    detail.value = null
  } finally {
    loading.value = false
  }
}

function isMultiFull(question) {
  if (question.type !== Q_TYPE_MULTI) return false
  const limit = question.maxChoice
  if (limit == null || limit <= 0) return false
  const picked = answers[question.id] || []
  return picked.length >= limit
}

function isOptionDisabled(question, optionId) {
  if (question.type !== Q_TYPE_MULTI) return false
  const picked = answers[question.id] || []
  return !picked.includes(optionId) && isMultiFull(question)
}

function selectSingle(question, optionId) {
  answers[question.id] = optionId
  activeQuestionId.value = question.id
}

function toggleMulti(question, optionId) {
  activeQuestionId.value = question.id
  const picked = Array.isArray(answers[question.id]) ? [...answers[question.id]] : []
  const idx = picked.indexOf(optionId)
  if (idx >= 0) {
    picked.splice(idx, 1)
    answers[question.id] = picked
    return
  }
  if (isOptionDisabled(question, optionId)) return
  picked.push(optionId)
  answers[question.id] = picked
}

function isOptionSelected(question, optionId) {
  if (question.type === Q_TYPE_MULTI) {
    return Array.isArray(answers[question.id]) && answers[question.id].includes(optionId)
  }
  return answers[question.id] === optionId
}

function multiHint(question) {
  const picked = (answers[question.id] || []).length
  const limit = question.maxChoice
  if (limit == null || limit <= 0) {
    return picked > 0 ? `已选 ${picked} 项` : '可多选'
  }
  return `最多选 ${limit} 项 · 已选 ${picked}/${limit}`
}

function typeLabel(type) {
  return Q_TYPE_LABEL[type] || '未知题型'
}

function requireLoginToAnswer() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}

function scrollToQuestion(questionId, highlightError = true) {
  activeQuestionId.value = questionId
  const target = document.querySelector(`[data-question-id="${questionId}"]`)
  if (target) {
    target.scrollIntoView({ behavior: 'smooth', block: 'center' })
    if (highlightError) {
      target.classList.add('q-error')
      setTimeout(() => target.classList.remove('q-error'), 1800)
    }
  }
}

function precheck() {
  for (let index = 0; index < questions.value.length; index += 1) {
    const question = questions.value[index]
    const value = answers[question.id]
    const empty = question.type === Q_TYPE_MULTI ? !value || value.length === 0 : !String(value || '').trim()
    if (question.required && empty) {
      return { message: `请先完成第 ${index + 1} 题（必答题）`, questionId: question.id }
    }
    if (question.type === Q_TYPE_MULTI && question.maxChoice > 0 && value && value.length > question.maxChoice) {
      return { message: `第 ${index + 1} 题最多选择 ${question.maxChoice} 项`, questionId: question.id }
    }
  }
  return null
}

function buildPayload() {
  return {
    answers: questions.value.map((question) => {
      const value = answers[question.id]
      if (question.type === Q_TYPE_TEXT) {
        return { questionId: question.id, textValue: String(value || '').trim() }
      }
      if (question.type === Q_TYPE_MULTI) {
        return { questionId: question.id, optionIds: [...(value || [])] }
      }
      return { questionId: question.id, optionIds: value == null || value === '' ? [] : [value] }
    }),
    durationSec: startedAt ? Math.max(0, Math.round((Date.now() - startedAt) / 1000)) : null,
  }
}

async function onSubmit() {
  const problem = precheck()
  if (problem) {
    submitTip.value = problem.message
    ElMessage.warning(problem.message)
    scrollToQuestion(problem.questionId, true)
    return
  }
  submitTip.value = ''
  submitting.value = true
  try {
    const result = await submitAnswers(surveyId.value, buildPayload())
    ElMessage.success('答卷已提交，感谢你的参与')
    await router.replace(`/result/${result.sheetId}`)
  } catch (error) {
    if (error && error.code === 40901) {
      ElMessage.warning('你已提交过本问卷，正在打开结果')
      try {
        const data = await surveyDetail(surveyId.value)
        if (data.submitted && data.sheetId) {
          await router.replace(`/result/${data.sheetId}`)
          return
        }
      } catch (ignored) {
        // 回看失败时保留在当前页
      }
    }
    if (error && error.code === 40001 && error.data) {
      scrollToQuestion(error.data, true)
    }
    submitTip.value = error?.message || '提交失败，请稍后重试'
    ElMessage.error(submitTip.value)
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="answer-page">
    <!-- 吸顶实时答题进度条（GPU scaleX 零回流） -->
    <div v-if="detail && questions.length > 0" class="progress-rail">
      <div class="progress-rail__track">
        <div
          class="progress-rail__bar"
          :style="{ transform: `scaleX(${progressPercent / 100})` }"
        />
      </div>
      <div class="progress-rail__inner">
        <div class="progress-info">
          <span class="progress-label">作答进度</span>
          <span class="progress-fraction mono">{{ answeredCount }} / {{ questions.length }}</span>
          <span class="progress-pct mono">{{ animatedPercent }}%</span>
        </div>

        <div class="progress-dots" aria-label="题目快速跳转">
          <button
            v-for="(q, idx) in questions"
            :key="q.id"
            type="button"
            class="q-dot"
            :class="{
              'is-answered': isQuestionAnswered(q),
              'is-required': q.required && !isQuestionAnswered(q),
              'is-current': activeQuestionId === q.id,
            }"
            :aria-current="activeQuestionId === q.id ? 'step' : undefined"
            :title="`第 ${idx + 1} 题${q.required ? '（必答）' : ''}`"
            @click="scrollToQuestion(q.id, false)"
          >
            {{ idx + 1 }}
          </button>
        </div>
      </div>
    </div>

    <main class="answer-container">
      <!-- 首次加载等几何骨架屏 -->
      <div v-if="loading && !detail" class="answer-skeleton" aria-busy="true" aria-label="正在加载问卷">
        <div class="survey-header-card">
          <div class="header-accent-bar" />
          <div class="header-body">
            <div class="header-chips">
              <SkeletonBlock width="76px" height="24px" radius="999px" />
              <SkeletonBlock width="94px" height="24px" radius="999px" />
            </div>
            <SkeletonBlock width="68%" height="28px" radius="8px" />
            <div style="margin-top: 12px; display: flex; flex-direction: column; gap: 8px">
              <SkeletonBlock width="94%" height="15px" radius="6px" />
              <SkeletonBlock width="58%" height="15px" radius="6px" />
            </div>
          </div>
        </div>
        <div v-for="n in 2" :key="n" class="question-card" style="margin-bottom: 16px">
          <div style="display: flex; gap: 14px; margin-bottom: 18px">
            <SkeletonBlock width="32px" height="28px" radius="8px" />
            <div style="flex: 1; display: flex; flex-direction: column; gap: 8px">
              <SkeletonBlock width="72%" height="20px" radius="6px" />
              <SkeletonBlock width="54px" height="18px" radius="999px" />
            </div>
          </div>
          <div style="display: flex; flex-direction: column; gap: 10px">
            <SkeletonBlock width="100%" height="50px" radius="12px" />
            <SkeletonBlock width="100%" height="50px" radius="12px" />
            <SkeletonBlock width="100%" height="50px" radius="12px" />
          </div>
        </div>
      </div>

      <div v-else-if="!loading && !detail" class="empty-wrap page-card">
        <el-empty description="该问卷不存在或尚未开放填写">
          <el-button type="primary" @click="router.push('/')">返回问卷广场</el-button>
        </el-empty>
      </div>

      <template v-else-if="detail">
        <!-- 问卷头卡 -->
        <header class="survey-header-card animate-in">
          <div class="header-accent-bar" />
          <div class="header-body">
            <div class="header-chips">
              <span class="meta-pill">
                <el-icon><Document /></el-icon>
                <span class="num">共 {{ questions.length }} 题</span>
              </span>
              <span class="meta-pill">
                <el-icon><Clock /></el-icon>
                <span class="num">预计 {{ Math.max(1, Math.ceil(questions.length * 0.4)) }} 分钟</span>
              </span>
              <span class="meta-pill meta-pill--required">带 * 为必答题</span>
            </div>

            <h1 class="survey-title">{{ detail.survey.title }}</h1>
            <p v-if="detail.survey.description" class="survey-desc">{{ detail.survey.description }}</p>

            <div v-if="!isLogged()" class="guest-banner">
              <div class="guest-banner__text">
                <el-icon><Lock /></el-icon>
                <span>当前为预览模式，登录后即可提交你的回答。</span>
              </div>
              <el-button size="small" type="primary" @click="requireLoginToAnswer">立即登录</el-button>
            </div>
          </div>
        </header>

        <!-- 题目卡片流 -->
        <div class="question-stack">
          <section
            v-for="(question, index) in questions"
            :key="question.id"
            class="question-card"
            :class="{
              'is-answered': isQuestionAnswered(question),
              'is-current': activeQuestionId === question.id,
            }"
            :data-question-id="question.id"
          >
            <div class="q-head">
              <span class="q-index mono">{{ String(index + 1).padStart(2, '0') }}</span>
              <div class="q-head-main">
                <div class="q-title-row">
                  <h2 class="q-title">
                    <span>{{ question.title }}</span>
                    <span v-if="question.required" class="q-star" title="必答题">*</span>
                  </h2>
                </div>
                <div class="q-badges">
                  <span class="q-type-chip">{{ typeLabel(question.type) }}</span>
                  <span v-if="question.type === Q_TYPE_MULTI" class="q-hint num">{{ multiHint(question) }}</span>
                  <span v-if="isQuestionAnswered(question)" class="q-done-mark">
                    <el-icon><Check /></el-icon>已作答
                  </span>
                </div>
              </div>
            </div>

            <!-- 单选题：整行卡片选项 -->
            <div
              v-if="question.type === Q_TYPE_SINGLE"
              class="option-grid"
              role="radiogroup"
              :aria-label="question.title"
            >
              <button
                v-for="(option, i) in question.options"
                :key="option.id"
                type="button"
                role="radio"
                :aria-checked="isOptionSelected(question, option.id)"
                class="option-tile"
                :class="{ 'is-selected': isOptionSelected(question, option.id) }"
                @click="selectSingle(question, option.id)"
              >
                <span class="option-key mono">{{ optionLabel(i) }}</span>
                <span class="option-content">{{ option.content }}</span>
                <span class="option-indicator option-indicator--radio" aria-hidden="true">
                  <svg class="check-svg" viewBox="0 0 14 14" fill="none">
                    <path
                      d="M3 7.3L5.7 10L11 4.4"
                      stroke="currentColor"
                      stroke-width="2"
                      stroke-linecap="round"
                      stroke-linejoin="round"
                    />
                  </svg>
                </span>
              </button>
            </div>

            <!-- 多选题：整行卡片选项（含上限置灰） -->
            <div
              v-else-if="question.type === Q_TYPE_MULTI"
              class="option-grid"
              role="group"
              :aria-label="question.title"
            >
              <button
                v-for="(option, i) in question.options"
                :key="option.id"
                type="button"
                role="checkbox"
                :aria-checked="isOptionSelected(question, option.id)"
                :disabled="isOptionDisabled(question, option.id)"
                class="option-tile"
                :class="{
                  'is-selected': isOptionSelected(question, option.id),
                  'is-disabled': isOptionDisabled(question, option.id),
                }"
                @click="toggleMulti(question, option.id)"
              >
                <span class="option-key mono">{{ optionLabel(i) }}</span>
                <span class="option-content">{{ option.content }}</span>
                <span class="option-indicator option-indicator--checkbox" aria-hidden="true">
                  <svg class="check-svg" viewBox="0 0 14 14" fill="none">
                    <path
                      d="M3 7.3L5.7 10L11 4.4"
                      stroke="currentColor"
                      stroke-width="2"
                      stroke-linecap="round"
                      stroke-linejoin="round"
                    />
                  </svg>
                </span>
              </button>
            </div>

            <!-- 填空题 -->
            <div v-else-if="question.type === Q_TYPE_TEXT" class="text-answer-wrap">
              <el-input
                v-model="answers[question.id]"
                type="textarea"
                :rows="4"
                :maxlength="TEXT_ANSWER_MAX"
                show-word-limit
                resize="vertical"
                :placeholder="`请输入你的回答（最多 ${TEXT_ANSWER_MAX} 字）`"
              />
            </div>

            <el-empty v-else description="暂不支持此题型" :image-size="56" />
          </section>
        </div>

        <!-- 底部提交栏 -->
        <footer class="submit-bar">
          <Transition name="swap-fade" mode="out-in">
            <div :key="submitStatusKey" class="submit-bar__status">
              <template v-if="submitTip">
                <el-icon class="tip-icon-warn"><WarningFilled /></el-icon>
                <span class="tip-warn">{{ submitTip }}</span>
              </template>
              <template v-else-if="!isLogged()">
                <span class="tip-normal">登录后即可提交答卷并保存结果记录</span>
              </template>
              <template v-else-if="requiredRemaining > 0">
                <span class="tip-normal">还有 <strong class="num">{{ requiredRemaining }}</strong> 道必答题待完成</span>
              </template>
              <template v-else>
                <span class="tip-ready">全部必答题已完成，确认无误即可提交</span>
              </template>
            </div>
          </Transition>

          <div class="submit-bar__actions">
            <el-button
              v-if="!isLogged()"
              type="primary"
              size="large"
              class="btn-accent submit-cta"
              @click="requireLoginToAnswer"
            >
              登录后作答
            </el-button>
            <el-button
              v-else
              type="primary"
              size="large"
              class="btn-accent submit-cta"
              :loading="submitting"
              @click="onSubmit"
            >
              提交答卷
            </el-button>
          </div>
        </footer>
      </template>
    </main>
  </div>
</template>

<style scoped>
/* 吸顶实时进度栏 */
.progress-rail {
  position: sticky;
  top: var(--topbar-height);
  z-index: 30;
  background: rgba(255, 255, 255, 0.9);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--border-subtle);
}

.progress-rail__track {
  height: 3px;
  background: var(--bg-subtle);
  overflow: hidden;
}

.progress-rail__bar {
  height: 100%;
  width: 100%;
  transform-origin: left center;
  background: linear-gradient(90deg, var(--accent), #818cf8);
  transition: transform 280ms var(--ease-out);
  will-change: transform;
}

.progress-rail__inner {
  max-width: var(--reading-max-width);
  margin: 0 auto;
  padding: 10px 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.progress-info {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.progress-label {
  font-size: 12.5px;
  color: var(--text-tertiary);
  font-weight: 500;
}

.progress-fraction {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-primary);
}

.progress-pct {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--accent-text);
  background: var(--accent-soft);
  padding: 1px 7px;
  border-radius: var(--radius-pill);
}

.progress-dots {
  display: flex;
  align-items: center;
  gap: 5px;
  overflow-x: auto;
  padding: 2px 0;
  scrollbar-width: none;
}

.progress-dots::-webkit-scrollbar {
  display: none;
}

.q-dot {
  appearance: none;
  border: 1px solid var(--border-default);
  background: var(--bg-surface);
  color: var(--text-tertiary);
  min-width: 24px;
  height: 24px;
  padding: 0 5px;
  border-radius: 7px;
  font-size: 11.5px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  cursor: pointer;
  transition:
    background-color 160ms var(--ease-out),
    border-color 160ms var(--ease-out),
    color 160ms var(--ease-out),
    box-shadow 180ms var(--ease-out),
    transform 120ms var(--ease-out);
  flex-shrink: 0;
}

.q-dot:hover {
  border-color: var(--accent);
  color: var(--accent);
}

.q-dot:active {
  transform: scale(0.92);
}

.q-dot.is-answered {
  background: var(--accent);
  border-color: var(--accent);
  color: #ffffff;
}

.q-dot.is-required {
  border-style: dashed;
}

.q-dot.is-current {
  border-color: var(--accent);
  box-shadow: 0 0 0 2.5px rgba(79, 70, 229, 0.2);
  transform: scale(1.06);
}

/* 主阅读区 */
.answer-container {
  max-width: var(--reading-max-width);
  margin: 0 auto;
  padding: 28px 20px 68px;
  min-height: 360px;
}

.empty-wrap {
  padding: 48px 20px;
}

/* 问卷头卡 */
.survey-header-card {
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-sm);
  overflow: hidden;
  margin-bottom: 20px;
}

.header-accent-bar {
  height: 5px;
  background: linear-gradient(90deg, #0f172a 0%, #4f46e5 55%, #818cf8 100%);
}

.header-body {
  padding: 26px 28px 24px;
}

.header-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 14px;
}

.meta-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 10px;
  border-radius: var(--radius-pill);
  background: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 500;
}

.meta-pill--required {
  background: var(--danger-soft);
  color: var(--danger-text);
}

.survey-title {
  margin: 0;
  font-size: 24px;
  font-weight: 680;
  letter-spacing: -0.025em;
  color: var(--text-primary);
  line-height: 1.35;
}

.survey-desc {
  margin: 10px 0 0;
  font-size: 14.5px;
  line-height: 1.65;
  color: var(--text-secondary);
  white-space: pre-wrap;
}

.guest-banner {
  margin-top: 18px;
  padding: 12px 14px;
  border-radius: var(--radius-md);
  background: var(--accent-soft);
  border: 1px solid var(--accent-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.guest-banner__text {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 500;
  color: var(--accent-text);
}

/* 题目卡片 */
.question-stack {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.question-card {
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  padding: 24px 26px;
  box-shadow: var(--shadow-xs);
  transition: border-color 200ms var(--ease-out), box-shadow 200ms var(--ease-out);
}

.question-card:focus-within,
.question-card.is-current {
  border-color: var(--accent-border);
  box-shadow: var(--shadow-sm);
}

.q-head {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  margin-bottom: 18px;
}

.q-index {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 32px;
  height: 28px;
  padding: 0 7px;
  border-radius: 8px;
  background: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 12.5px;
  font-weight: 650;
  flex-shrink: 0;
  transition: background-color 180ms var(--ease-out), color 180ms var(--ease-out);
}

.question-card.is-answered .q-index {
  background: var(--accent-soft);
  color: var(--accent-text);
}

.q-head-main {
  flex: 1;
  min-width: 0;
}

.q-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  line-height: 1.5;
  color: var(--text-primary);
}

.q-star {
  color: var(--danger);
  margin-left: 4px;
  font-weight: 700;
}

.q-badges {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 6px;
}

.q-type-chip {
  font-size: 11.5px;
  font-weight: 550;
  color: var(--text-tertiary);
  background: var(--bg-muted);
  padding: 1px 8px;
  border-radius: var(--radius-pill);
}

.q-hint {
  font-size: 12px;
  color: var(--accent-text);
  font-weight: 500;
}

.q-done-mark {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  font-size: 11.5px;
  font-weight: 550;
  color: var(--success-text);
}

/* 卡片化选项 */
.option-grid {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.option-tile {
  appearance: none;
  width: 100%;
  text-align: left;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 15px;
  border-radius: var(--radius-md);
  border: 1.5px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-primary);
  cursor: pointer;
  transition:
    background-color 150ms var(--ease-out),
    border-color 150ms var(--ease-out),
    box-shadow 150ms var(--ease-out),
    transform 80ms var(--ease-press);
}

.option-tile:hover:not(:disabled) {
  border-color: var(--border-strong);
  background: var(--bg-hover);
}

.option-tile:active:not(:disabled) {
  transform: scale(0.992);
}

.option-tile.is-selected {
  border-color: var(--accent);
  background: var(--accent-soft);
  box-shadow: 0 0 0 1px rgba(79, 70, 229, 0.14);
}

.option-tile.is-disabled {
  opacity: 0.48;
  cursor: not-allowed;
  background: var(--bg-subtle);
}

.option-key {
  width: 26px;
  height: 26px;
  border-radius: 7px;
  border: 1px solid var(--border-default);
  background: var(--bg-canvas);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 650;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  transition: all 160ms var(--ease-out);
}

.option-tile.is-selected .option-key {
  background: var(--accent);
  border-color: var(--accent);
  color: #ffffff;
}

.option-content {
  flex: 1;
  font-size: 14.5px;
  line-height: 1.5;
  color: var(--text-primary);
  word-break: break-word;
}

.option-tile.is-selected .option-content {
  font-weight: 550;
  color: var(--ink);
}

.option-indicator {
  width: 20px;
  height: 20px;
  border: 1.5px solid var(--border-strong);
  background: var(--bg-surface);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  color: #ffffff;
  transition:
    background-color 160ms var(--ease-out),
    border-color 160ms var(--ease-out),
    transform 190ms var(--ease-spring);
}

.option-indicator--radio {
  border-radius: 50%;
}

.option-indicator--checkbox {
  border-radius: 6px;
}

.check-svg {
  width: 12px;
  height: 12px;
  display: block;
}

.check-svg path {
  stroke-dasharray: 20;
  stroke-dashoffset: 20;
  opacity: 0;
  transition: stroke-dashoffset 220ms var(--ease-out), opacity 120ms ease-out;
}

.option-tile.is-selected .option-indicator {
  background: var(--accent);
  border-color: var(--accent);
  transform: scale(1.06);
}

.option-tile.is-selected .check-svg path {
  stroke-dashoffset: 0;
  opacity: 1;
}

/* 错误震动高亮 */
@keyframes errorShake {
  0%, 100% { transform: translateX(0); }
  20% { transform: translateX(-5px); }
  45% { transform: translateX(5px); }
  70% { transform: translateX(-3px); }
}

.q-error {
  border-color: var(--danger) !important;
  box-shadow: var(--ring-danger) !important;
  animation: errorShake 360ms var(--ease-out);
}

/* 底部提交栏 */
.submit-bar {
  margin-top: 24px;
  padding: 18px 24px;
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-sm);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.submit-bar__status {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13.5px;
}

.tip-normal {
  color: var(--text-secondary);
}

.tip-ready {
  color: var(--success-text);
  font-weight: 550;
}

.tip-icon-warn {
  color: var(--danger);
  font-size: 16px;
}

.tip-warn {
  color: var(--danger-text);
  font-weight: 550;
}

.submit-cta {
  min-width: 148px;
  height: 44px;
  border-radius: var(--radius-md);
  font-size: 14.5px;
  font-weight: 600;
}

@media (max-width: 640px) {
  .answer-container {
    padding: 18px 14px 48px;
  }
  .header-body,
  .question-card {
    padding: 20px 18px;
  }
  .survey-title {
    font-size: 20px;
  }
  .submit-bar {
    flex-direction: column;
    align-items: stretch;
  }
  .submit-cta {
    width: 100%;
  }
}
</style>
