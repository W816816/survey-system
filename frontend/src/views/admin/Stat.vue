<script setup>
// 问卷统计页（FR-16、BR-12、§4.3、§4.9、DM-15）：
// 1. 按题统计选项人数与占比，单选/多选占比分母均为该问卷有效答卷数，多选题各选项之和可超过 100%；
// 2. 填空题列出非空原文列表（Vue 默认转义防 XSS，严禁 v-html）；
// 3. 被逻辑删除但仍有有效答卷引用的题目/选项按原 id 还原并标注「（已删除）」；
// 4. 条形图使用纯 CSS div 实现，不引入 ECharts 等重型图表库（§1.5）。
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { surveyStat } from '@/api/admin'
import {
  optionLabel,
  Q_TYPE_LABEL,
  Q_TYPE_MULTI,
  Q_TYPE_TEXT,
  SURVEY_STATUS_LABEL,
  SURVEY_STATUS_TAG,
} from '@/constants'

const route = useRoute()
const router = useRouter()

const scope = computed(() => (route.path.startsWith('/my-admin') ? 'my' : 'admin'))
const prefix = computed(() => (scope.value === 'my' ? '/my-admin' : '/admin'))
const surveyId = computed(() => route.params.id)

const loading = ref(false)
const errorMsg = ref('')
const stat = ref(null)

const statusTag = computed(() => SURVEY_STATUS_TAG[stat.value?.status] || 'info')
const statusText = computed(() => stat.value?.statusName || SURVEY_STATUS_LABEL[stat.value?.status] || '未知')

function typeLabel(type) {
  return Q_TYPE_LABEL[type] || '未知题型'
}

function formatPercent(percent) {
  const value = Number(percent || 0)
  return `${value.toFixed(1)}%`
}

function barWidth(percent) {
  const value = Number(percent || 0)
  const clamped = Math.max(0, Math.min(100, value))
  return `${clamped}%`
}

async function load() {
  if (!surveyId.value) return
  loading.value = true
  errorMsg.value = ''
  try {
    stat.value = await surveyStat(scope.value, surveyId.value)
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
  <div v-loading="loading" class="stat-page">
    <div class="header-bar">
      <el-page-header @back="router.push(`${prefix}/surveys`)">
        <template #content>
          <span class="page-title">问卷统计</span>
          <el-tag v-if="stat" :type="statusTag" size="small" class="status-tag">{{ statusText }}</el-tag>
        </template>
      </el-page-header>
      <div class="header-actions">
        <el-button size="small" :loading="loading" @click="load">刷新</el-button>
        <el-button size="small" @click="router.push(`${prefix}/surveys/${surveyId}`)">问卷详情</el-button>
      </div>
    </div>

    <el-result
      v-if="!loading && errorMsg"
      icon="error"
      title="无法加载统计数据"
      :sub-title="errorMsg"
    >
      <template #extra>
        <el-button type="primary" @click="load">重试</el-button>
        <el-button @click="router.push(`${prefix}/surveys`)">返回问卷列表</el-button>
      </template>
    </el-result>

    <template v-else-if="stat">
      <el-card shadow="never" class="summary-card">
        <div class="summary-top">
          <div class="summary-info">
            <h2 class="survey-title">{{ stat.title }}</h2>
            <p v-if="stat.description" class="survey-desc">{{ stat.description }}</p>
          </div>
          <div class="summary-metrics">
            <div class="metric-box">
              <div class="metric-value">{{ stat.sheetCount }}</div>
              <div class="metric-label">有效答卷数</div>
            </div>
            <div class="metric-box">
              <div class="metric-value">{{ stat.questions.length }}</div>
              <div class="metric-label">统计题数</div>
            </div>
          </div>
        </div>
        <p class="denominator-note">
          统计口径说明：单选与多选题选项占比均以有效答卷数为分母，多选题各选项之和可超过 100%。
        </p>
      </el-card>

      <el-card v-if="stat.sheetCount === 0" shadow="never" class="empty-card">
        <el-empty description="暂无有效答卷（当前共 0 份答卷）">
          <p class="empty-tip">
            该问卷当前共 {{ stat.questions.length }} 道题，收到答卷后将在此展示各题选项分布与填空原文。
          </p>
          <el-button type="primary" @click="load">刷新数据</el-button>
          <el-button @click="router.push(`${prefix}/surveys`)">返回问卷列表</el-button>
        </el-empty>
      </el-card>

      <template v-else>
        <el-empty v-if="stat.questions.length === 0" description="暂无可统计题目" />

        <el-card
          v-for="(question, qIndex) in stat.questions"
          :key="question.questionId"
          shadow="never"
          class="question-card"
          :class="{ 'question-deleted': question.deleted }"
        >
          <div class="question-head">
            <div class="question-title-wrap">
              <span class="question-no">{{ qIndex + 1 }}.</span>
              <span class="question-title">{{ question.title }}</span>
              <el-tag size="small" effect="plain">{{ typeLabel(question.type) }}</el-tag>
              <el-tag v-if="question.required" size="small" type="danger" effect="plain">必填</el-tag>
            </div>
            <span class="question-meta">
              {{ question.type === Q_TYPE_TEXT ? `有效回答 ${question.texts.length} 条` : `作答 ${question.answeredCount} 人` }}
            </span>
          </div>

          <template v-if="question.type === Q_TYPE_TEXT">
            <div v-if="question.texts.length === 0" class="text-empty">暂无有效文本作答</div>
            <ul v-else class="text-list">
              <li v-for="(text, tIndex) in question.texts" :key="`${question.questionId}-${tIndex}`" class="text-item">
                <span class="text-index">#{{ tIndex + 1 }}</span>
                <span class="text-content">{{ text }}</span>
              </li>
            </ul>
          </template>

          <template v-else>
            <div v-if="question.options.length === 0" class="text-empty">暂无选项数据</div>
            <div v-else class="option-list">
              <div
                v-for="(opt, oIndex) in question.options"
                :key="opt.optionId"
                class="option-row"
                :class="{ 'option-deleted': opt.deleted }"
              >
                <div class="option-header">
                  <span class="option-text">
                    <span class="option-letter">{{ optionLabel(oIndex) }}.</span>
                    {{ opt.content }}
                  </span>
                  <span class="option-nums">
                    <strong>{{ opt.count }}</strong> 人
                    <span class="option-pct">({{ formatPercent(opt.percent) }})</span>
                  </span>
                </div>
                <div class="bar-track" role="progressbar" :aria-valuenow="opt.percent" aria-valuemin="0" aria-valuemax="100">
                  <div
                    class="bar-fill"
                    :class="{
                      'bar-multi': question.type === Q_TYPE_MULTI,
                      'bar-deleted': opt.deleted || question.deleted,
                    }"
                    :style="{ width: barWidth(opt.percent) }"
                  />
                </div>
              </div>
            </div>
            <p v-if="question.type === Q_TYPE_MULTI" class="multi-note">
              多选题占比以有效答卷数（共 {{ stat.sheetCount }} 份）为分母，各选项之和可超过 100%。
            </p>
          </template>
        </el-card>
      </template>
    </template>
  </div>
</template>

<style scoped>
.stat-page {
  max-width: 960px;
}

.header-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.page-title {
  font-weight: 600;
}

.status-tag {
  margin-left: 8px;
}

.header-actions {
  display: flex;
  gap: 8px;
}

.summary-card {
  margin-bottom: 16px;
}

.summary-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
}

.summary-info {
  flex: 1;
  min-width: 240px;
}

.survey-title {
  margin: 0 0 6px;
  font-size: 20px;
  color: #303133;
}

.survey-desc {
  margin: 0;
  color: #606266;
  font-size: 13px;
  line-height: 1.6;
}

.summary-metrics {
  display: flex;
  gap: 12px;
}

.metric-box {
  min-width: 96px;
  padding: 10px 16px;
  border-radius: 6px;
  background: #f5f7fa;
  text-align: center;
}

.metric-value {
  font-size: 24px;
  font-weight: 700;
  color: #409eff;
  line-height: 1.2;
}

.metric-label {
  margin-top: 4px;
  font-size: 12px;
  color: #909399;
}

.denominator-note {
  margin: 12px 0 0;
  padding: 8px 12px;
  border-radius: 4px;
  background: #ecf5ff;
  color: #337ecc;
  font-size: 13px;
  line-height: 1.5;
}

.empty-card {
  margin-bottom: 16px;
}

.empty-tip {
  margin: 0 0 12px;
  color: #909399;
  font-size: 13px;
}

.question-card {
  margin-bottom: 14px;
}

.question-deleted {
  border-style: dashed;
  background: #fafafa;
}

.question-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.question-title-wrap {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.question-deleted .question-title {
  color: #606266;
}

.question-no {
  color: #409eff;
}

.question-meta {
  font-size: 12px;
  color: #909399;
  white-space: nowrap;
}

.option-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.option-row {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.option-deleted .option-text {
  color: #909399;
}

.option-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  font-size: 14px;
  color: #303133;
}

.option-text {
  word-break: break-word;
}

.option-letter {
  margin-right: 4px;
  font-weight: 600;
  color: #606266;
}

.option-nums {
  flex-shrink: 0;
  font-size: 13px;
  color: #606266;
}

.option-pct {
  margin-left: 4px;
  color: #909399;
}

.bar-track {
  width: 100%;
  height: 12px;
  border-radius: 999px;
  background: #ebeef5;
  overflow: hidden;
}

.bar-fill {
  height: 100%;
  border-radius: 999px;
  background: #409eff;
  transition: width 0.3s ease;
}

.bar-multi {
  background: #67c23a;
}

.bar-deleted {
  background: #909399;
}

.multi-note {
  margin: 12px 0 0;
  font-size: 12px;
  color: #909399;
}

.text-empty {
  color: #909399;
  font-size: 13px;
  padding: 6px 0;
}

.text-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.text-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 6px;
  background: #f5f7fa;
  font-size: 13px;
  line-height: 1.6;
  color: #303133;
}

.text-index {
  flex-shrink: 0;
  color: #909399;
  font-size: 12px;
  min-width: 28px;
}

.text-content {
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
