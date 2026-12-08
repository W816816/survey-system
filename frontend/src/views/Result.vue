<script setup>
// 提交结果 / 单份答卷只读回看：还原本人已提交的选项与填空原文
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Calendar, Check, Clock, DocumentChecked, List } from '@element-plus/icons-vue'
import { sheetDetail } from '@/api/survey'
import { optionLabel, Q_TYPE_LABEL, Q_TYPE_TEXT } from '@/constants'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const detail = ref(null)

function typeLabel(type) {
  return Q_TYPE_LABEL[type] || '未知题型'
}

function durationText(seconds) {
  if (seconds == null) return '未记录'
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  return minutes > 0 ? `${minutes} 分 ${rest} 秒` : `${rest} 秒`
}

async function load() {
  loading.value = true
  try {
    detail.value = await sheetDetail(route.params.sheetId)
  } catch (error) {
    ElMessage.error(error.message || '答卷不存在或无权查看')
    detail.value = null
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <main v-loading="loading" class="result-main">
      <div v-if="!loading && !detail" class="empty-card page-card">
        <el-empty description="该答卷不存在或暂无查看权限">
          <el-button type="primary" @click="router.push('/')">返回问卷广场</el-button>
          <el-button @click="router.push('/my')">查看我的答卷</el-button>
        </el-empty>
      </div>

      <template v-else-if="detail">
        <!-- 提交成功仪式感摘要卡 -->
        <section class="success-hero animate-in">
          <div class="success-badge" aria-hidden="true">
            <span class="success-badge__ring" />
            <svg class="success-check" viewBox="0 0 28 28" fill="none">
              <path
                d="M7 14.5L11.8 19.3L21 9.5"
                stroke="currentColor"
                stroke-width="2.6"
                stroke-linecap="round"
                stroke-linejoin="round"
              />
            </svg>
          </div>
          <h1 class="success-title">答卷已提交保存</h1>
          <p class="success-sub">感谢你的认真作答，以下为你本次提交的完整记录（只读存档）。</p>

          <div class="summary-grid">
            <div class="summary-cell">
              <span class="summary-label"><el-icon><Calendar /></el-icon>提交时间</span>
              <span class="summary-value mono">{{ detail.submitTime }}</span>
            </div>
            <div class="summary-cell">
              <span class="summary-label"><el-icon><Clock /></el-icon>作答耗时</span>
              <span class="summary-value num">{{ durationText(detail.durationSec) }}</span>
            </div>
            <div class="summary-cell">
              <span class="summary-label"><el-icon><DocumentChecked /></el-icon>题目总数</span>
              <span class="summary-value num">{{ detail.answers.length }} 题</span>
            </div>
          </div>
        </section>

        <!-- 问卷信息 -->
        <section class="survey-meta-card">
          <div class="survey-meta-eyebrow">问卷内容回顾</div>
          <h2 class="survey-meta-title">{{ detail.survey.title }}</h2>
          <p v-if="detail.survey.description" class="survey-meta-desc">{{ detail.survey.description }}</p>
        </section>

        <!-- 逐题回看 -->
        <div class="answer-list">
          <article
            v-for="(answer, index) in detail.answers"
            :key="answer.questionId"
            class="review-card review-card--enter"
            :style="{ '--stagger-delay': `${Math.min(index, 5) * 36}ms` }"
          >
            <div class="review-head">
              <span class="review-no mono">{{ String(index + 1).padStart(2, '0') }}</span>
              <div class="review-head-text">
                <h3 class="review-title">{{ answer.title }}</h3>
                <span class="review-type">{{ typeLabel(answer.type) }}</span>
              </div>
            </div>

            <template v-if="answer.type === Q_TYPE_TEXT">
              <div class="text-answer-box" :class="{ 'is-empty': !answer.textValue }">
                {{ answer.textValue || '未填写内容' }}
              </div>
            </template>

            <div v-else class="review-options">
              <div
                v-for="(option, i) in answer.options"
                :key="option.id"
                class="review-option"
                :class="{ 'is-chosen': option.chosen }"
              >
                <span class="review-key mono">{{ optionLabel(i) }}</span>
                <span class="review-content">{{ option.content }}</span>
                <span v-if="option.chosen" class="chosen-tag">
                  <el-icon><Check /></el-icon>已选择
                </span>
              </div>
            </div>
          </article>
        </div>

        <footer class="result-actions">
          <el-button size="large" @click="router.push('/my')">
            <el-icon style="margin-right: 6px"><List /></el-icon>
            我的答卷
          </el-button>
          <el-button type="primary" size="large" @click="router.push('/')">
            <el-icon style="margin-right: 6px"><ArrowLeft /></el-icon>
            返回问卷广场
          </el-button>
        </footer>
      </template>
  </main>
</template>

<style scoped>
.result-main {
  max-width: var(--reading-max-width);
  margin: 0 auto;
  padding: 28px 20px 68px;
  min-height: 360px;
}

.empty-card {
  padding: 48px 20px;
}

.success-hero {
  text-align: center;
  padding: 32px 28px 26px;
  border-radius: var(--radius-xl);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-sm);
  margin-bottom: 18px;
}

.success-badge {
  position: relative;
  width: 54px;
  height: 54px;
  margin: 0 auto 14px;
  border-radius: 50%;
  background: var(--success-soft);
  border: 1px solid var(--success-border);
  color: var(--success);
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 0 0 8px rgba(5, 150, 105, 0.06);
  animation: badgePop 420ms var(--ease-spring) both;
}

.success-badge__ring {
  position: absolute;
  inset: -4px;
  border-radius: 50%;
  border: 1.5px solid var(--success-border);
  pointer-events: none;
  animation: successRingPulse 760ms var(--ease-out) 160ms both;
}

.success-check {
  width: 26px;
  height: 26px;
}

.success-check path {
  stroke-dasharray: 28;
  stroke-dashoffset: 28;
  animation: checkStrokeDraw 420ms var(--ease-out) 160ms forwards;
}

@keyframes badgePop {
  0% {
    opacity: 0;
    transform: scale(0.82);
  }
  100% {
    opacity: 1;
    transform: scale(1);
  }
}

@keyframes successRingPulse {
  0% {
    opacity: 0.75;
    transform: scale(0.95);
  }
  100% {
    opacity: 0;
    transform: scale(1.55);
  }
}

@keyframes checkStrokeDraw {
  to {
    stroke-dashoffset: 0;
  }
}

.success-title {
  margin: 0;
  font-size: 23px;
  font-weight: 680;
  letter-spacing: -0.025em;
  color: var(--text-primary);
}

.success-sub {
  margin: 8px 0 0;
  font-size: 13.5px;
  color: var(--text-tertiary);
}

.summary-grid {
  margin-top: 22px;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.summary-cell {
  padding: 12px 14px;
  border-radius: var(--radius-md);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.summary-label {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  color: var(--text-tertiary);
}

.summary-value {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.survey-meta-card {
  padding: 20px 24px;
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  margin-bottom: 16px;
}

.survey-meta-eyebrow {
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--accent-text);
  margin-bottom: 6px;
}

.survey-meta-title {
  margin: 0;
  font-size: 19px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.survey-meta-desc {
  margin: 6px 0 0;
  font-size: 13.5px;
  color: var(--text-secondary);
  line-height: 1.6;
}

.answer-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.review-card {
  padding: 22px 24px;
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-xs);
}

.review-card--enter {
  animation: fadeSlideUp 280ms var(--ease-out) both;
  animation-delay: var(--stagger-delay, 0ms);
}

.review-head {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.review-no {
  min-width: 30px;
  height: 26px;
  border-radius: 7px;
  background: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 650;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.review-head-text {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.review-title {
  margin: 0;
  font-size: 15.5px;
  font-weight: 600;
  color: var(--text-primary);
  line-height: 1.45;
}

.review-type {
  font-size: 11.5px;
  font-weight: 550;
  color: var(--text-tertiary);
  background: var(--bg-muted);
  padding: 1px 8px;
  border-radius: var(--radius-pill);
}

.text-answer-box {
  padding: 14px 16px;
  border-radius: var(--radius-md);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
  color: var(--text-primary);
  font-size: 14px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.text-answer-box.is-empty {
  color: var(--text-muted);
  font-style: italic;
}

.review-options {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.review-option {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 14px;
  border-radius: var(--radius-md);
  border: 1px solid var(--border-subtle);
  background: var(--bg-canvas);
  color: var(--text-tertiary);
}

.review-option.is-chosen {
  border-color: var(--accent-border);
  background: var(--accent-soft);
  color: var(--text-primary);
}

.review-key {
  width: 24px;
  height: 24px;
  border-radius: 6px;
  background: var(--bg-surface);
  border: 1px solid var(--border-default);
  font-size: 11.5px;
  font-weight: 650;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.review-option.is-chosen .review-key {
  background: var(--accent);
  border-color: var(--accent);
  color: #ffffff;
}

.review-content {
  flex: 1;
  font-size: 14px;
  word-break: break-word;
}

.review-option.is-chosen .review-content {
  font-weight: 550;
}

.chosen-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--accent-text);
  flex-shrink: 0;
}

.result-actions {
  margin-top: 24px;
  display: flex;
  justify-content: center;
  gap: 12px;
}

@media (max-width: 640px) {
  .summary-grid {
    grid-template-columns: 1fr;
  }
  .result-main {
    padding: 20px 14px 48px;
  }
  .review-card {
    padding: 18px 16px;
  }
}
</style>
