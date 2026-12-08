<script setup>
// 管理端答卷详情：完整还原单份答卷的选项与填空内容（含逻辑删除的历史题与选项）
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Check } from '@element-plus/icons-vue'
import { adminSheetDetail } from '@/api/admin'
import { optionLabel, Q_TYPE_LABEL, Q_TYPE_TEXT } from '@/constants'

const route = useRoute()
const router = useRouter()

const scope = computed(() => (route.path.startsWith('/my-admin') ? 'my' : 'admin'))
const loading = ref(false)
const detail = ref(null)

function typeLabel(type) {
  return Q_TYPE_LABEL[type] || '未知题型'
}

function durationText(seconds) {
  if (seconds == null) return '—'
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  return minutes > 0 ? `${minutes} 分 ${rest} 秒` : `${rest} 秒`
}

async function load() {
  loading.value = true
  try {
    detail.value = await adminSheetDetail(scope.value, route.params.id)
  } catch (error) {
    ElMessage.error(error.message || '答卷不存在')
    detail.value = null
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="detail-page">
    <header class="detail-header">
      <button type="button" class="back-btn" @click="router.back()">
        <el-icon><ArrowLeft /></el-icon>
        <span>返回列表</span>
      </button>
      <h1 class="detail-heading">答卷详情</h1>
      <span v-if="detail" class="mono id-pill">答卷 #{{ detail.sheetId }}</span>
    </header>

    <div v-if="!loading && !detail" class="empty-card page-card">
      <el-empty description="未找到该答卷记录">
        <el-button type="primary" @click="router.back()">返回上一页</el-button>
      </el-empty>
    </div>

    <template v-else-if="detail">
      <!-- 答卷元信息卡片 -->
      <section class="meta-card page-card">
        <div class="meta-survey-title">{{ detail.surveyTitle }}</div>
        <div class="meta-grid">
          <div class="meta-item">
            <span class="meta-label">答卷编号</span>
            <span class="meta-val mono">#{{ detail.sheetId }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">提交人</span>
            <span class="meta-val">{{ detail.submitterName }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">提交时间</span>
            <span class="meta-val mono">{{ detail.submitTime }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">作答耗时</span>
            <span class="meta-val num">{{ durationText(detail.durationSec) }}</span>
          </div>
        </div>
      </section>

      <!-- 逐题作答内容 -->
      <div class="answer-stack">
        <article v-for="(answer, index) in detail.answers" :key="answer.questionId" class="answer-card page-card">
          <div class="q-head">
            <span class="q-no mono">{{ String(index + 1).padStart(2, '0') }}</span>
            <div class="q-title-wrap">
              <h2 class="q-title">{{ answer.title }}</h2>
              <span class="q-type">{{ typeLabel(answer.type) }}</span>
            </div>
          </div>

          <div v-if="answer.type === Q_TYPE_TEXT" class="text-box" :class="{ 'is-empty': !answer.textValue }">
            {{ answer.textValue || '未填写内容' }}
          </div>

          <div v-else class="opt-stack">
            <div
              v-for="(option, i) in answer.options"
              :key="option.id"
              class="opt-item"
              :class="{ 'is-chosen': option.chosen }"
            >
              <span class="opt-key mono">{{ optionLabel(i) }}</span>
              <span class="opt-content">{{ option.content }}</span>
              <span v-if="option.chosen" class="chosen-badge">
                <el-icon><Check /></el-icon>已选
              </span>
            </div>
          </div>
        </article>
      </div>
    </template>
  </div>
</template>

<style scoped>
.detail-page {
  max-width: 860px;
}

.detail-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 18px;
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
  transition: all 150ms var(--ease-out);
}

.back-btn:hover {
  color: var(--text-primary);
  border-color: var(--border-strong);
}

.detail-heading {
  margin: 0;
  font-size: 20px;
  font-weight: 650;
  letter-spacing: -0.02em;
}

.id-pill {
  padding: 2px 9px;
  border-radius: var(--radius-pill);
  background: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 600;
}

.empty-card {
  padding: 48px 20px;
}

.meta-card {
  padding: 22px 24px;
  margin-bottom: 18px;
}

.meta-survey-title {
  font-size: 18px;
  font-weight: 640;
  color: var(--text-primary);
  margin-bottom: 16px;
}

.meta-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.meta-item {
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.meta-label {
  font-size: 11.5px;
  color: var(--text-tertiary);
}

.meta-val {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-primary);
}

.answer-stack {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.answer-card {
  padding: 20px 22px;
}

.q-head {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.q-no {
  min-width: 28px;
  height: 24px;
  border-radius: 6px;
  background: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 650;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.q-title-wrap {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.q-title {
  margin: 0;
  font-size: 15px;
  font-weight: 620;
  color: var(--text-primary);
}

.q-type {
  font-size: 11.5px;
  color: var(--text-tertiary);
  background: var(--bg-muted);
  padding: 1px 8px;
  border-radius: var(--radius-pill);
}

.text-box {
  padding: 13px 15px;
  border-radius: var(--radius-md);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
  font-size: 14px;
  line-height: 1.6;
  color: var(--text-primary);
  white-space: pre-wrap;
  word-break: break-word;
}

.text-box.is-empty {
  color: var(--text-muted);
  font-style: italic;
}

.opt-stack {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.opt-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 13px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border-subtle);
  background: var(--bg-canvas);
  color: var(--text-tertiary);
}

.opt-item.is-chosen {
  background: var(--accent-soft);
  border-color: var(--accent-border);
  color: var(--text-primary);
}

.opt-key {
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

.opt-item.is-chosen .opt-key {
  background: var(--accent);
  border-color: var(--accent);
  color: #ffffff;
}

.opt-content {
  flex: 1;
  font-size: 14px;
  word-break: break-word;
}

.opt-item.is-chosen .opt-content {
  font-weight: 550;
}

.chosen-badge {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  font-size: 12px;
  font-weight: 600;
  color: var(--accent-text);
}

@media (max-width: 720px) {
  .meta-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
