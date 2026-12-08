<script setup>
// 问卷基本信息编辑与状态控制（草稿 / 发布 / 关闭 / 重新开放）
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Check, DataAnalysis, EditPen, Lock, WarningFilled } from '@element-plus/icons-vue'
import { closeSurvey, publishSurvey, reopenSurvey, surveyDetail, updateSurvey } from '@/api/admin'
import {
  SURVEY_CLOSED,
  SURVEY_DESC_MAX,
  SURVEY_PUBLISHED,
  SURVEY_STATUS_LABEL,
  SURVEY_TITLE_MAX,
} from '@/constants'

const route = useRoute()
const router = useRouter()

const scope = computed(() => (route.path.startsWith('/my-admin') ? 'my' : 'admin'))
const id = computed(() => route.params.id)
const prefix = computed(() => (scope.value === 'my' ? '/my-admin' : '/admin'))

const loading = ref(false)
const saving = ref(false)
const detail = ref(null)
const form = reactive({ title: '', description: '' })

const statusText = computed(() => SURVEY_STATUS_LABEL[detail.value?.status] || '未知')
const statusClass = computed(() => {
  if (detail.value?.status === SURVEY_PUBLISHED) return 'status-pill--success'
  if (detail.value?.status === SURVEY_CLOSED) return 'status-pill--warning'
  return 'status-pill--info'
})

async function load() {
  loading.value = true
  try {
    const data = await surveyDetail(scope.value, id.value)
    detail.value = data
    form.title = data.title || ''
    form.description = data.description || ''
  } catch (error) {
    ElMessage.error(error.message || '加载问卷失败')
    await router.replace(`${prefix.value}/surveys`)
  } finally {
    loading.value = false
  }
}

async function onSave() {
  if (!form.title.trim()) {
    ElMessage.warning('问卷标题不能为空')
    return
  }
  saving.value = true
  try {
    const data = await updateSurvey(scope.value, id.value, {
      title: form.title.trim(),
      description: form.description.trim(),
    })
    detail.value = data
    ElMessage.success('基本信息已保存')
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function run(action, successText) {
  try {
    detail.value = await action()
    ElMessage.success(successText)
  } catch (error) {
    ElMessage.error(error.message || '操作失败')
  }
}

const onPublish = () => run(() => publishSurvey(scope.value, id.value), '问卷已发布上线')
const onClose = () => run(() => closeSurvey(scope.value, id.value), '问卷已关闭')
const onReopen = () => run(() => reopenSurvey(scope.value, id.value), '问卷已重新开放')

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="edit-page">
    <!-- 顶部栏 -->
    <header class="edit-header">
      <div class="edit-header__left">
        <button type="button" class="back-btn" @click="router.push(`${prefix}/surveys`)">
          <el-icon><ArrowLeft /></el-icon>
          <span>返回列表</span>
        </button>
        <h1 class="page-heading">编辑问卷</h1>
        <span v-if="detail" class="status-pill" :class="statusClass">
          <span class="dot" />
          {{ statusText }}
        </span>
      </div>

      <div class="edit-header__right">
        <el-button @click="router.push(`${prefix}/surveys/${id}/questions`)">
          <el-icon style="margin-right: 5px"><EditPen /></el-icon>
          题目编排
        </el-button>
        <el-button @click="router.push(`${prefix}/surveys/${id}/stat`)">
          <el-icon style="margin-right: 5px"><DataAnalysis /></el-icon>
          统计分析
        </el-button>
        <el-button v-if="detail && detail.status === 0" type="success" @click="onPublish">
          <el-icon style="margin-right: 4px"><Check /></el-icon>
          发布问卷
        </el-button>
        <el-button v-if="detail && detail.status === 1" type="warning" plain @click="onClose">
          关闭收集
        </el-button>
        <el-button v-if="detail && detail.status === 2" type="success" plain @click="onReopen">
          重新开放
        </el-button>
      </div>
    </header>

    <!-- 状态提示条 -->
    <div v-if="detail && detail.status === 0 && !detail.publishable" class="notice-banner notice-banner--warn">
      <el-icon><WarningFilled /></el-icon>
      <span>当前尚未满足发布条件：请先添加至少 1 道题目，且每道选择题包含不少于 2 个选项。</span>
      <el-button link type="warning" @click="router.push(`${prefix}/surveys/${id}/questions`)">去添加题目 →</el-button>
    </div>

    <div v-if="detail && detail.typeLocked" class="notice-banner notice-banner--info">
      <el-icon><Lock /></el-icon>
      <span>当前问卷已进入结构锁定状态：你可以修改标题、描述与题目/选项文案，但不能增减题目、调整顺序或更改题型。</span>
    </div>

    <!-- 主内容双栏布局 -->
    <div class="edit-grid">
      <section class="form-card page-card">
        <h2 class="card-heading">基础信息</h2>
        <p class="card-sub">这些信息将展示在问卷广场与答题页顶部</p>

        <el-form label-position="top" class="edit-form" @submit.prevent="onSave">
          <el-form-item label="问卷标题" required>
            <el-input
              v-model="form.title"
              :maxlength="SURVEY_TITLE_MAX"
              show-word-limit
              placeholder="输入清晰的问卷标题"
            />
          </el-form-item>

          <el-form-item label="问卷描述">
            <el-input
              v-model="form.description"
              type="textarea"
              :rows="5"
              :maxlength="SURVEY_DESC_MAX"
              show-word-limit
              placeholder="介绍调研背景、隐私承诺或预计填写时间"
            />
          </el-form-item>

          <div class="form-footer">
            <el-button type="primary" :loading="saving" @click="onSave">保存修改</el-button>
            <el-button @click="router.push(`${prefix}/surveys/${id}/questions`)">前往题目编排</el-button>
          </div>
        </el-form>
      </section>

      <aside v-if="detail" class="meta-card page-card">
        <h2 class="card-heading">问卷档案</h2>

        <div class="meta-stats">
          <div class="meta-stat">
            <span class="meta-stat__label">题目数量</span>
            <span class="meta-stat__value num">{{ detail.questionCount }}</span>
          </div>
          <div class="meta-stat">
            <span class="meta-stat__label">收到答卷</span>
            <span class="meta-stat__value num">{{ detail.sheetCount }}</span>
          </div>
        </div>

        <dl class="meta-list">
          <div class="meta-row">
            <dt>问卷编号</dt>
            <dd class="mono">#{{ detail.id }}</dd>
          </div>
          <div class="meta-row">
            <dt>创建人</dt>
            <dd>{{ detail.creatorName || '—' }}</dd>
          </div>
          <div class="meta-row">
            <dt>创建时间</dt>
            <dd class="mono">{{ detail.createTime || '—' }}</dd>
          </div>
          <div class="meta-row">
            <dt>最后更新</dt>
            <dd class="mono">{{ detail.updateTime || '—' }}</dd>
          </div>
        </dl>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.edit-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}

.edit-header__left {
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
  transition: all 150ms var(--ease-out);
}

.back-btn:hover {
  color: var(--text-primary);
  border-color: var(--border-strong);
}

.page-heading {
  margin: 0;
  font-size: 20px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.edit-header__right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.notice-banner {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 16px;
  border-radius: var(--radius-md);
  font-size: 13px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.notice-banner--warn {
  background: var(--warning-soft);
  border: 1px solid var(--warning-border);
  color: var(--warning-text);
}

.notice-banner--info {
  background: var(--info-soft);
  border: 1px solid var(--info-border);
  color: var(--info-text);
}

.edit-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.5fr) minmax(260px, 0.85fr);
  gap: 18px;
  align-items: start;
}

.form-card,
.meta-card {
  padding: 24px;
}

.card-heading {
  margin: 0;
  font-size: 15.5px;
  font-weight: 630;
  color: var(--text-primary);
}

.card-sub {
  margin: 4px 0 20px;
  font-size: 13px;
  color: var(--text-tertiary);
}

.form-footer {
  display: flex;
  gap: 10px;
  padding-top: 6px;
}

.meta-stats {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin: 16px 0 18px;
}

.meta-stat {
  padding: 14px;
  border-radius: var(--radius-md);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.meta-stat__label {
  font-size: 12px;
  color: var(--text-tertiary);
}

.meta-stat__value {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
  line-height: 1.15;
}

.meta-list {
  margin: 0;
  display: flex;
  flex-direction: column;
}

.meta-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 0;
  border-top: 1px solid var(--border-subtle);
  font-size: 13px;
}

.meta-row dt {
  color: var(--text-tertiary);
}

.meta-row dd {
  margin: 0;
  color: var(--text-primary);
  font-weight: 500;
  text-align: right;
}

@media (max-width: 860px) {
  .edit-grid {
    grid-template-columns: 1fr;
  }
}
</style>
