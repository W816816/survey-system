<script setup>
// 问卷统计分析页：纯 CSS 可视化（不引重型图表库），Vue 模板转义防 XSS（严禁 v-html）
// 单选与多选占比分母均为该问卷有效答卷数；支持还原逻辑删除的题目与选项
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Document, EditPen, Files, InfoFilled, Refresh } from '@element-plus/icons-vue'
import { surveyStat } from '@/api/admin'
import SkeletonBlock from '@/components/SkeletonBlock.vue'
import { useCountUp } from '@/composables/useCountUp'
import {
  optionLabel,
  Q_TYPE_LABEL,
  Q_TYPE_MULTI,
  Q_TYPE_TEXT,
  SURVEY_CLOSED,
  SURVEY_PUBLISHED,
  SURVEY_STATUS_LABEL,
} from '@/constants'

const route = useRoute()
const router = useRouter()

const scope = computed(() => (route.path.startsWith('/my-admin') ? 'my' : 'admin'))
const prefix = computed(() => (scope.value === 'my' ? '/my-admin' : '/admin'))
const surveyId = computed(() => route.params.id)

const loading = ref(false)
const errorMsg = ref('')
const stat = ref(null)
const revealedIds = ref(new Set())
let revealObserver = null

const animatedSheetCount = useCountUp(() => stat.value?.sheetCount || 0, { duration: 420 })
const animatedQuestionCount = useCountUp(() => stat.value?.questions?.length || 0, { duration: 380 })

const statusText = computed(() => stat.value?.statusName || SURVEY_STATUS_LABEL[stat.value?.status] || '未知')
const statusClass = computed(() => {
  if (stat.value?.status === SURVEY_PUBLISHED) return 'status-pill--success'
  if (stat.value?.status === SURVEY_CLOSED) return 'status-pill--warning'
  return 'status-pill--info'
})

function typeLabel(type) {
  return Q_TYPE_LABEL[type] || '未知题型'
}

function formatPercent(percent) {
  const value = Number(percent || 0)
  return `${value.toFixed(1)}%`
}

function barScale(questionId, percent) {
  if (!revealedIds.value.has(questionId)) return 0
  const value = Number(percent || 0)
  return Math.max(0, Math.min(100, value)) / 100
}

function setupRevealObserver() {
  if (revealObserver) {
    revealObserver.disconnect()
    revealObserver = null
  }
  const questions = stat.value?.questions || []
  if (typeof IntersectionObserver === 'undefined') {
    revealedIds.value = new Set(questions.map((q) => q.questionId))
    return
  }
  const cards = document.querySelectorAll('.q-stat-card[data-stat-qid]')
  revealObserver = new IntersectionObserver(
    (entries) => {
      let changed = false
      const next = new Set(revealedIds.value)
      for (const entry of entries) {
        if (entry.isIntersecting) {
          const qid = Number(entry.target.getAttribute('data-stat-qid'))
          if (Number.isFinite(qid) && !next.has(qid)) {
            next.add(qid)
            changed = true
          }
          revealObserver?.unobserve(entry.target)
        }
      }
      if (changed) revealedIds.value = next
    },
    { threshold: 0.12 },
  )
  cards.forEach((card) => revealObserver.observe(card))
}

onBeforeUnmount(() => {
  if (revealObserver) {
    revealObserver.disconnect()
    revealObserver = null
  }
})

function isTopOption(question, opt) {
  if (!question.options || question.options.length === 0) return false
  const max = Math.max(...question.options.map((o) => Number(o.count || 0)))
  return max > 0 && Number(opt.count || 0) === max && !opt.deleted && !question.deleted
}

async function load() {
  if (!surveyId.value) return
  loading.value = true
  errorMsg.value = ''
  revealedIds.value = new Set()
  try {
    stat.value = await surveyStat(scope.value, surveyId.value)
    await nextTick()
    setupRevealObserver()
  } catch (error) {
    stat.value = null
    errorMsg.value = error.message || '加载统计数据失败'
    ElMessage.error(errorMsg.value)
  } finally {
    loading.value = false
  }
}

onMounted(load)
watch(() => [route.params.id, scope.value], load)
</script>

<template>
  <div class="stat-page">
    <!-- 顶部栏 -->
    <header class="stat-header">
      <div class="stat-header__left">
        <button type="button" class="back-btn" @click="router.push(`${prefix}/surveys`)">
          <el-icon><ArrowLeft /></el-icon>
          <span>返回列表</span>
        </button>
        <h1 class="stat-heading">统计分析</h1>
        <span v-if="stat" class="status-pill" :class="statusClass">
          <span class="dot" />
          {{ statusText }}
        </span>
      </div>

      <div class="stat-header__right">
        <el-button :loading="loading" @click="load">
          <el-icon style="margin-right: 4px"><Refresh /></el-icon>
          刷新
        </el-button>
        <el-button @click="router.push({ path: `${prefix}/sheets`, query: { surveyId } })">
          <el-icon style="margin-right: 4px"><Files /></el-icon>
          答卷明细
        </el-button>
        <el-button @click="router.push(`${prefix}/surveys/${surveyId}`)">
          <el-icon style="margin-right: 4px"><EditPen /></el-icon>
          编辑问卷
        </el-button>
      </div>
    </header>

    <!-- 首次加载等几何骨架屏 -->
    <div v-if="loading && !stat" class="stat-skeleton" aria-busy="true" aria-label="正在加载统计数据">
      <div class="summary-card page-card">
        <div class="summary-main">
          <div class="summary-info" style="display: flex; flex-direction: column; gap: 10px">
            <SkeletonBlock width="84px" height="14px" radius="6px" />
            <SkeletonBlock width="62%" height="26px" radius="8px" />
            <SkeletonBlock width="80%" height="14px" radius="6px" />
          </div>
          <div class="summary-kpis">
            <SkeletonBlock width="112px" height="72px" radius="12px" />
            <SkeletonBlock width="112px" height="72px" radius="12px" />
          </div>
        </div>
      </div>
      <div v-for="n in 2" :key="n" class="q-stat-card page-card" style="margin-bottom: 14px">
        <div style="display: flex; gap: 12px; margin-bottom: 18px">
          <SkeletonBlock width="30px" height="26px" radius="7px" />
          <div style="flex: 1; display: flex; flex-direction: column; gap: 8px">
            <SkeletonBlock width="65%" height="18px" radius="6px" />
            <SkeletonBlock width="96px" height="18px" radius="999px" />
          </div>
        </div>
        <div style="display: flex; flex-direction: column; gap: 14px">
          <SkeletonBlock width="100%" height="28px" radius="8px" />
          <SkeletonBlock width="100%" height="28px" radius="8px" />
          <SkeletonBlock width="100%" height="28px" radius="8px" />
        </div>
      </div>
    </div>

    <div v-else-if="!loading && errorMsg" class="error-card page-card">
      <el-result icon="error" title="无法加载统计数据" :sub-title="errorMsg">
        <template #extra>
          <el-button type="primary" @click="load">重试</el-button>
          <el-button @click="router.push(`${prefix}/surveys`)">返回问卷列表</el-button>
        </template>
      </el-result>
    </div>

    <template v-else-if="stat">
      <!-- 顶部摘要卡片 -->
      <section class="summary-card page-card">
        <div class="summary-main">
          <div class="summary-info">
            <div class="summary-eyebrow">问卷数据洞察</div>
            <h2 class="survey-title">{{ stat.title }}</h2>
            <p v-if="stat.description" class="survey-desc">{{ stat.description }}</p>
          </div>

          <div class="summary-kpis">
            <div class="kpi-pill kpi-pill--accent">
              <span class="kpi-pill__label">有效答卷数</span>
              <span class="kpi-pill__val num">{{ animatedSheetCount }}</span>
            </div>
            <div class="kpi-pill">
              <span class="kpi-pill__label">统计题数</span>
              <span class="kpi-pill__val num">{{ animatedQuestionCount }}</span>
            </div>
          </div>
        </div>

        <div class="caliber-note">
          <el-icon><InfoFilled /></el-icon>
          <span>统计口径：单选与多选题选项占比均以有效答卷总数为分母，因此多选题各选项百分比之和可能超过 100%。</span>
        </div>
      </section>

      <!-- 0 答卷空态 -->
      <div v-if="stat.sheetCount === 0" class="empty-card page-card">
        <el-empty description="暂未收到有效答卷">
          <p class="empty-tip">
            当前问卷共有 {{ stat.questions.length }} 道题，待用户提交答卷后将在此实时呈现选项分布与填空汇总。
          </p>
          <el-button type="primary" @click="load">刷新数据</el-button>
          <el-button @click="router.push(`${prefix}/surveys`)">返回列表</el-button>
        </el-empty>
      </div>

      <!-- 逐题分析卡片流 -->
      <template v-else>
        <div v-if="stat.questions.length === 0" class="empty-card page-card">
          <el-empty description="暂无可统计题目" />
        </div>

        <div v-else class="question-stack">
          <article
            v-for="(question, qIndex) in stat.questions"
            :key="question.questionId"
            :data-stat-qid="question.questionId"
            class="q-stat-card page-card"
            :class="{ 'is-deleted': question.deleted }"
          >
            <div class="q-stat-head">
              <div class="q-stat-left">
                <span class="q-no mono">{{ String(qIndex + 1).padStart(2, '0') }}</span>
                <div>
                  <h3 class="q-title">{{ question.title }}</h3>
                  <div class="q-tags">
                    <el-tag size="small" type="info">{{ typeLabel(question.type) }}</el-tag>
                    <el-tag v-if="question.required" size="small" type="danger">必答</el-tag>
                    <el-tag v-if="question.deleted" size="small" type="warning">已删除题（历史存档）</el-tag>
                  </div>
                </div>
              </div>

              <div class="q-stat-count num">
                <el-icon><Document /></el-icon>
                <span>
                  {{
                    question.type === Q_TYPE_TEXT
                      ? `有效文本 ${question.texts.length} 条`
                      : `有效作答 ${question.answeredCount} 人`
                  }}
                </span>
              </div>
            </div>

            <!-- 填空题原文墙 -->
            <template v-if="question.type === Q_TYPE_TEXT">
              <div v-if="question.texts.length === 0" class="text-empty">暂无有效文本回答</div>
              <ul v-else class="text-wall">
                <li
                  v-for="(text, tIndex) in question.texts"
                  :key="`${question.questionId}-${tIndex}`"
                  class="text-bubble"
                >
                  <span class="text-seq mono">#{{ String(tIndex + 1).padStart(2, '0') }}</span>
                  <span class="text-body">{{ text }}</span>
                </li>
              </ul>
            </template>

            <!-- 选择题纯 CSS 占比条 -->
            <template v-else>
              <div v-if="question.options.length === 0" class="text-empty">暂无选项数据</div>
              <div v-else class="bar-list">
                <div
                  v-for="(opt, oIndex) in question.options"
                  :key="opt.optionId"
                  class="bar-item"
                  :class="{
                    'is-top': isTopOption(question, opt),
                    'is-deleted': opt.deleted,
                  }"
                >
                  <div class="bar-item__head">
                    <div class="bar-item__label">
                      <span class="opt-key mono">{{ optionLabel(oIndex) }}</span>
                      <span class="opt-content">{{ opt.content }}</span>
                      <span v-if="isTopOption(question, opt)" class="top-badge">最高</span>
                    </div>
                    <div class="bar-item__metrics mono">
                      <span class="metric-count">{{ opt.count }} 票</span>
                      <span class="metric-pct">{{ formatPercent(opt.percent) }}</span>
                    </div>
                  </div>

                  <div
                    class="bar-track"
                    role="progressbar"
                    :aria-valuenow="opt.percent"
                    aria-valuemin="0"
                    aria-valuemax="100"
                  >
                    <div
                      class="bar-fill"
                      :class="{
                        'bar-fill--multi': question.type === Q_TYPE_MULTI,
                        'bar-fill--deleted': opt.deleted || question.deleted,
                      }"
                      :style="{
                        transform: `scaleX(${barScale(question.questionId, opt.percent)})`,
                        transitionDelay: `${Math.min(oIndex, 7) * 38}ms`,
                      }"
                    />
                  </div>
                </div>
              </div>

              <p v-if="question.type === Q_TYPE_MULTI" class="multi-footnote">
                多选题按总有效答卷（{{ stat.sheetCount }} 份）计算各项占比，各选项之和可超过 100%。
              </p>
            </template>
          </article>
        </div>
      </template>
    </template>
  </div>
</template>

<style scoped>
.stat-page {
  max-width: 960px;
}

.stat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}

.stat-header__left {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.back-btn {
  appearance: none;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 32px;
  padding: 0 11px;
  border-radius: var(--radius-sm);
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

.back-btn .el-icon {
  transition: transform 160ms var(--ease-out);
}

.back-btn:hover {
  color: var(--text-primary);
  border-color: var(--border-strong);
}

.back-btn:hover .el-icon {
  transform: translateX(-2px);
}

.back-btn:active {
  transform: scale(0.97);
}

.stat-heading {
  margin: 0;
  font-size: 20px;
  font-weight: 650;
  letter-spacing: -0.02em;
}

.stat-header__right {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.summary-card {
  padding: 24px 26px 20px;
  margin-bottom: 18px;
}

.summary-main {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
}

.summary-info {
  flex: 1;
  min-width: 240px;
}

.summary-eyebrow {
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--accent-text);
  margin-bottom: 6px;
}

.survey-title {
  margin: 0;
  font-size: 22px;
  font-weight: 680;
  letter-spacing: -0.025em;
  color: var(--text-primary);
}

.survey-desc {
  margin: 8px 0 0;
  font-size: 13.5px;
  color: var(--text-secondary);
  line-height: 1.6;
}

.summary-kpis {
  display: flex;
  gap: 12px;
}

.kpi-pill {
  min-width: 112px;
  padding: 12px 18px;
  border-radius: var(--radius-md);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  align-items: center;
}

.kpi-pill--accent {
  background: var(--accent-soft);
  border-color: var(--accent-border);
}

.kpi-pill__label {
  font-size: 12px;
  color: var(--text-tertiary);
}

.kpi-pill__val {
  margin-top: 2px;
  font-size: 28px;
  font-weight: 720;
  letter-spacing: -0.03em;
  color: var(--text-primary);
  line-height: 1.2;
}

.kpi-pill--accent .kpi-pill__val {
  color: var(--accent-text);
}

.caliber-note {
  margin-top: 18px;
  padding: 10px 14px;
  border-radius: var(--radius-sm);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
  color: var(--text-secondary);
}

.empty-card,
.error-card {
  padding: 40px 20px;
}

.empty-tip {
  margin: 0 0 14px;
  font-size: 13px;
  color: var(--text-tertiary);
}

.question-stack {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.q-stat-card {
  padding: 22px 24px;
}

.q-stat-card.is-deleted {
  border-style: dashed;
  background: #fafafa;
}

.q-stat-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}

.q-stat-left {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  flex: 1;
  min-width: 0;
}

.q-no {
  min-width: 30px;
  height: 26px;
  border-radius: 7px;
  background: var(--accent-soft);
  color: var(--accent-text);
  font-size: 12px;
  font-weight: 650;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.q-title {
  margin: 0;
  font-size: 15.5px;
  font-weight: 620;
  color: var(--text-primary);
  line-height: 1.45;
}

.q-tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 6px;
}

.q-stat-count {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  border-radius: var(--radius-pill);
  background: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 550;
  white-space: nowrap;
}

.bar-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.bar-item {
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding: 6px 8px;
  margin: -6px -8px;
  border-radius: var(--radius-sm);
  transition: background-color 150ms var(--ease-out);
}

.bar-item:hover {
  background: var(--bg-canvas);
}

.bar-item.is-deleted .opt-content {
  color: var(--text-tertiary);
}

.bar-item__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.bar-item__label {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 0;
  flex: 1;
}

.opt-key {
  width: 22px;
  height: 22px;
  border-radius: 6px;
  background: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 11px;
  font-weight: 650;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.bar-item.is-top .opt-key {
  background: var(--accent);
  color: #ffffff;
}

.opt-content {
  font-size: 14px;
  color: var(--text-primary);
  word-break: break-word;
}

.bar-item.is-top .opt-content {
  font-weight: 600;
}

.top-badge {
  padding: 1px 7px;
  border-radius: var(--radius-pill);
  background: var(--accent-soft);
  color: var(--accent-text);
  font-size: 11px;
  font-weight: 650;
  flex-shrink: 0;
}

.bar-item__metrics {
  display: inline-flex;
  align-items: baseline;
  gap: 10px;
  flex-shrink: 0;
  font-size: 13px;
}

.metric-count {
  color: var(--text-secondary);
}

.metric-pct {
  min-width: 52px;
  text-align: right;
  font-weight: 700;
  color: var(--text-primary);
}

.bar-track {
  width: 100%;
  height: 10px;
  border-radius: 999px;
  background: var(--bg-subtle);
  overflow: hidden;
}

.bar-fill {
  width: 100%;
  height: 100%;
  border-radius: 999px;
  transform-origin: left center;
  background: linear-gradient(90deg, #4f46e5, #818cf8);
  transition: transform 480ms var(--ease-out);
  will-change: transform;
}

.bar-fill--multi {
  background: linear-gradient(90deg, #059669, #34d399);
}

.bar-fill--deleted {
  background: #94a3b8;
}

.multi-footnote {
  margin: 14px 0 0;
  font-size: 12px;
  color: var(--text-tertiary);
}

.text-empty {
  padding: 8px 0;
  font-size: 13px;
  color: var(--text-tertiary);
}

.text-wall {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.text-bubble {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 12px 15px;
  border-radius: var(--radius-md);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
  font-size: 13.5px;
  line-height: 1.6;
  color: var(--text-primary);
}

.text-seq {
  font-size: 11.5px;
  font-weight: 650;
  color: var(--text-tertiary);
  padding-top: 2px;
  flex-shrink: 0;
}

.text-body {
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
