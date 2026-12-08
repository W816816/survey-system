<script setup>
// 题目编排工作室：支持批量添加、上下移序、编辑题干与属性、维护选项与删除
// 完整保留草稿可编辑 vs 已发布/有答卷锁定规则（逻辑删除/物理删除由服务端判定）
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  Delete,
  EditPen,
  InfoFilled,
  Lock,
  Plus,
  WarningFilled,
} from '@element-plus/icons-vue'
import {
  addOption,
  batchAddQuestions,
  deleteOption,
  deleteQuestion,
  listQuestions,
  moveQuestion,
  surveyDetail,
  updateOption,
  updateQuestion,
} from '@/api/admin'
import {
  MAX_OPTIONS_PER_QUESTION,
  MIN_OPTIONS_FOR_PUBLISH,
  OPTION_CONTENT_MAX,
  Q_TYPE_LABEL,
  Q_TYPE_MULTI,
  Q_TYPE_SINGLE,
  Q_TYPE_TEXT,
  QUESTION_TITLE_MAX,
  SURVEY_CLOSED,
  SURVEY_PUBLISHED,
  SURVEY_STATUS_LABEL,
  isChoiceType,
} from '@/constants'
import MorphBubbleModal from '@/components/MorphBubbleModal.vue'

const route = useRoute()
const router = useRouter()

const scope = computed(() => (route.path.startsWith('/my-admin') ? 'my' : 'admin'))
const surveyId = computed(() => route.params.id)
const prefix = computed(() => (scope.value === 'my' ? '/my-admin' : '/admin'))

const loading = ref(false)
const survey = ref(null)
const questions = ref([])
const justMovedId = ref(null)
let movedTimer = 0
let batchUidSeq = 1

// 批量新增气泡卡片弹窗
const batchVisible = ref(false)
const batchOrigin = ref(null)
const batchSaving = ref(false)
const batchRows = ref([])

// 单题编辑气泡卡片弹窗
const editVisible = ref(false)
const editOrigin = ref(null)
const editSaving = ref(false)
const editForm = reactive({ id: null, type: Q_TYPE_SINGLE, title: '', required: true, maxChoice: null })

function captureOrigin(event) {
  const el = event?.target?.closest?.('button, a, [role="button"]') || event?.currentTarget
  if (!el || !el.getBoundingClientRect) return null
  const r = el.getBoundingClientRect()
  return { left: r.left, top: r.top, width: r.width, height: r.height }
}

const typeOptions = [
  { value: Q_TYPE_SINGLE, label: Q_TYPE_LABEL[Q_TYPE_SINGLE] },
  { value: Q_TYPE_MULTI, label: Q_TYPE_LABEL[Q_TYPE_MULTI] },
  { value: Q_TYPE_TEXT, label: Q_TYPE_LABEL[Q_TYPE_TEXT] },
]

const statusText = computed(() => SURVEY_STATUS_LABEL[survey.value?.status] || '未知')
const statusClass = computed(() => {
  if (survey.value?.status === SURVEY_PUBLISHED) return 'status-pill--success'
  if (survey.value?.status === SURVEY_CLOSED) return 'status-pill--warning'
  return 'status-pill--info'
})
const typeLocked = computed(() => Boolean(survey.value?.typeLocked))
const lockReason = computed(() =>
  Number(survey.value?.status) !== 0
    ? `问卷处于「${statusText.value}」状态，题目结构已锁定`
    : `该问卷已有 ${survey.value?.sheetCount ?? 0} 份答卷，题目结构已锁定`,
)

const newQuestion = () => ({
  _uid: batchUidSeq++,
  type: Q_TYPE_SINGLE,
  title: '',
  required: true,
  maxChoice: null,
  options: ['', ''],
})

async function load() {
  loading.value = true
  try {
    const [detail, list] = await Promise.all([
      surveyDetail(scope.value, surveyId.value),
      listQuestions(scope.value, surveyId.value),
    ])
    survey.value = detail
    questions.value = list || []
  } catch (error) {
    ElMessage.error(error.message || '加载题目失败')
    await router.replace(`${prefix.value}/surveys`)
  } finally {
    loading.value = false
  }
}

/* ---------------- 批量新增 ---------------- */

function openBatch(event) {
  batchOrigin.value = captureOrigin(event)
  batchRows.value = [newQuestion()]
  batchVisible.value = true
}

function addBatchRow() {
  if (batchRows.value.length >= 50) {
    ElMessage.warning('单次最多批量添加 50 道题目')
    return
  }
  batchRows.value.push(newQuestion())
}

function removeBatchRow(index) {
  batchRows.value.splice(index, 1)
}

function onBatchTypeChange(row) {
  if (!isChoiceType(row.type)) {
    row.options = []
  } else if (row.options.length < MIN_OPTIONS_FOR_PUBLISH) {
    row.options = Array.from({ length: MIN_OPTIONS_FOR_PUBLISH }, (_, i) => row.options[i] || '')
  }
  if (row.type !== Q_TYPE_MULTI) {
    row.maxChoice = null
  }
}

function batchPayload(row) {
  const options = isChoiceType(row.type) ? row.options.map((text) => text.trim()).filter(Boolean) : []
  return {
    type: row.type,
    title: row.title.trim(),
    required: Boolean(row.required),
    maxChoice: row.type === Q_TYPE_MULTI && row.maxChoice ? Number(row.maxChoice) : null,
    options,
  }
}

function validateBatch() {
  if (batchRows.value.length === 0) {
    ElMessage.warning('请至少添加 1 道题目')
    return false
  }
  for (const [index, row] of batchRows.value.entries()) {
    if (!row.title.trim()) {
      ElMessage.warning(`第 ${index + 1} 题题干不能为空`)
      return false
    }
    if (isChoiceType(row.type)) {
      const filled = row.options.filter((text) => text.trim()).length
      if (filled < MIN_OPTIONS_FOR_PUBLISH) {
        ElMessage.warning(`第 ${index + 1} 题至少需要 ${MIN_OPTIONS_FOR_PUBLISH} 个有效选项`)
        return false
      }
    }
    if (row.type === Q_TYPE_MULTI && row.maxChoice) {
      const total = row.options.filter((text) => text.trim()).length
      if (Number(row.maxChoice) > total) {
        ElMessage.warning(`第 ${index + 1} 题多选上限不能超过选项总数`)
        return false
      }
    }
  }
  return true
}

async function onSubmitBatch() {
  if (!validateBatch()) return
  batchSaving.value = true
  try {
    const created = await batchAddQuestions(scope.value, surveyId.value, batchRows.value.map(batchPayload))
    ElMessage.success(`已成功添加 ${created.count} 道题目`)
    batchVisible.value = false
    questions.value = await listQuestions(scope.value, surveyId.value)
    survey.value = await surveyDetail(scope.value, surveyId.value)
  } catch (error) {
    ElMessage.error(error.message || '批量添加失败，请检查题目内容')
  } finally {
    batchSaving.value = false
  }
}

/* ---------------- 单题编辑 ---------------- */

function openEdit(question, event) {
  editOrigin.value = captureOrigin(event)
  editForm.id = question.id
  editForm.type = question.type
  editForm.title = question.title
  editForm.required = Boolean(question.required)
  editForm.maxChoice = question.maxChoice == null ? null : question.maxChoice
  editVisible.value = true
}

async function onSubmitEdit() {
  if (!editForm.title.trim()) {
    ElMessage.warning('题干不能为空')
    return
  }
  editSaving.value = true
  try {
    questions.value = await updateQuestion(scope.value, editForm.id, {
      type: editForm.type,
      title: editForm.title.trim(),
      required: Boolean(editForm.required),
      maxChoice: editForm.type === Q_TYPE_MULTI && editForm.maxChoice ? Number(editForm.maxChoice) : null,
    })
    editVisible.value = false
    ElMessage.success('题目已更新')
    survey.value = await surveyDetail(scope.value, surveyId.value)
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    editSaving.value = false
  }
}

async function onMove(question, dir) {
  try {
    questions.value = await moveQuestion(scope.value, question.id, dir)
    justMovedId.value = question.id
    clearTimeout(movedTimer)
    movedTimer = window.setTimeout(() => {
      if (justMovedId.value === question.id) justMovedId.value = null
    }, 760)
  } catch (error) {
    ElMessage.error(error.message || '调整顺序失败')
  }
}

async function onDeleteQuestion(question) {
  try {
    await ElMessageBox.confirm(
      `确认删除第 ${question.sortOrder} 题「${question.title}」？${
        typeLocked.value
          ? '该问卷已锁定结构，删除后历史答卷记录仍会完整保留。'
          : '该问卷处于草稿且暂无答卷，删除后将自动重排题号。'
      }`,
      '删除题目',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' },
    )
  } catch (error) {
    return
  }
  try {
    const result = await deleteQuestion(scope.value, question.id)
    ElMessage.success(result.softDeleted ? '已删除题目（历史答卷已保留）' : '已删除并重排序号')
    questions.value = await listQuestions(scope.value, surveyId.value)
    survey.value = await surveyDetail(scope.value, surveyId.value)
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

/* ---------------- 选项维护 ---------------- */

async function onAddOption(question) {
  if (question.options.length >= MAX_OPTIONS_PER_QUESTION) {
    ElMessage.warning(`单题最多支持 ${MAX_OPTIONS_PER_QUESTION} 个选项`)
    return
  }
  if (typeLocked.value) {
    ElMessage.warning(`${lockReason.value}，无法新增选项`)
    return
  }
  try {
    const { value } = await ElMessageBox.prompt('请输入新选项内容（编号将按顺序自动生成）', '新增选项', {
      inputValidator: (text) => (text && text.trim() ? true : '选项内容不能为空'),
      inputMaxLength: OPTION_CONTENT_MAX,
      confirmButtonText: '添加',
      cancelButtonText: '取消',
    })
    questions.value = await addOption(scope.value, question.id, value.trim())
    ElMessage.success('选项已添加')
  } catch (error) {
    if (error !== 'cancel' && error?.message) {
      ElMessage.error(error.message)
    }
  }
}

async function onRenameOption(question, option) {
  const before = option.content
  try {
    const { value } = await ElMessageBox.prompt('修改选项展示文案', '编辑选项', {
      inputValue: before,
      inputValidator: (text) => (text && text.trim() ? true : '选项内容不能为空'),
      inputMaxLength: OPTION_CONTENT_MAX,
      confirmButtonText: '保存',
      cancelButtonText: '取消',
    })
    questions.value = await updateOption(scope.value, option.id, value.trim())
    ElMessage.success('选项文案已更新')
  } catch (error) {
    if (error !== 'cancel' && error?.message) {
      ElMessage.error(error.message)
    }
  }
}

async function onDeleteOption(question, option) {
  try {
    await ElMessageBox.confirm(
      `确认删除选项「${option.content}」？${typeLocked.value ? '历史答卷中的该选项记录仍会保留。' : ''}`,
      '删除选项',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch (error) {
    return
  }
  try {
    questions.value = await deleteOption(scope.value, option.id)
    ElMessage.success('选项已删除')
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="studio-page">
    <!-- 顶部栏 -->
    <header class="studio-header">
      <div class="studio-header__left">
        <button type="button" class="back-btn" @click="router.push(`${prefix}/surveys/${surveyId}`)">
          <el-icon><ArrowLeft /></el-icon>
          <span>返回问卷</span>
        </button>
        <div>
          <div class="studio-title-row">
            <h1 class="studio-heading">题目编排</h1>
            <span v-if="survey" class="status-pill" :class="statusClass">
              <span class="dot" />
              {{ statusText }}
            </span>
          </div>
          <p v-if="survey" class="studio-sub">
            {{ survey.title }} · <span class="num">共 {{ questions.length }} 题</span> ·
            <span class="num">{{ survey.sheetCount }} 份答卷</span>
          </p>
        </div>
      </div>

      <el-button type="primary" :disabled="typeLocked" @click="openBatch($event)">
        <el-icon style="margin-right: 5px"><Plus /></el-icon>
        批量添加题目
      </el-button>
    </header>

    <!-- 状态提示条 -->
    <div v-if="typeLocked" class="studio-notice studio-notice--warn">
      <el-icon><Lock /></el-icon>
      <span>{{ lockReason }}：仅可修改题干与选项文案；无法新增题目/选项、调序或切换题型。</span>
    </div>
    <div v-else-if="survey && survey.status === 0" class="studio-notice studio-notice--info">
      <el-icon><InfoFilled /></el-icon>
      <span>草稿模式下可自由增删改与排序。发布前需确保至少包含 1 道题，且每道选择题不少于 2 个选项。</span>
    </div>

    <!-- 空状态 -->
    <div v-if="!loading && questions.length === 0" class="empty-card page-card">
      <el-empty description="还没有任何题目，点击下方按钮开始设计问卷">
        <el-button type="primary" :disabled="typeLocked" @click="openBatch($event)">
          <el-icon style="margin-right: 5px"><Plus /></el-icon>
          添加第一道题
        </el-button>
      </el-empty>
    </div>

    <!-- 题目卡片流（Vue TransitionGroup FLIP 丝滑换位） -->
    <TransitionGroup v-else name="flip-list" tag="div" class="question-list">
      <article
        v-for="(question, index) in questions"
        :key="question.id"
        class="q-card page-card"
        :class="{ 'is-just-moved': justMovedId === question.id }"
      >
        <div class="q-card__head">
          <div class="q-card__title-wrap">
            <span class="q-no mono">{{ String(index + 1).padStart(2, '0') }}</span>
            <div class="q-title-block">
              <h2 class="q-title">{{ question.title }}</h2>
              <div class="q-tags">
                <el-tag size="small" type="info">{{ Q_TYPE_LABEL[question.type] }}</el-tag>
                <el-tag v-if="question.required" size="small" type="danger">必答</el-tag>
                <el-tag v-if="question.maxChoice" size="small" type="warning">
                  最多选 {{ question.maxChoice }} 项
                </el-tag>
              </div>
            </div>
          </div>

          <div class="q-card__ops">
            <el-tooltip content="上移一题" placement="top">
              <button
                type="button"
                class="icon-op-btn"
                :disabled="typeLocked || index === 0"
                @click="onMove(question, 'up')"
              >
                <el-icon><ArrowUp /></el-icon>
              </button>
            </el-tooltip>
            <el-tooltip content="下移一题" placement="top">
              <button
                type="button"
                class="icon-op-btn"
                :disabled="typeLocked || index === questions.length - 1"
                @click="onMove(question, 'down')"
              >
                <el-icon><ArrowDown /></el-icon>
              </button>
            </el-tooltip>
            <el-tooltip content="编辑题目" placement="top">
              <button type="button" class="icon-op-btn" @click="openEdit(question, $event)">
                <el-icon><EditPen /></el-icon>
              </button>
            </el-tooltip>
            <el-tooltip content="删除题目" placement="top">
              <button type="button" class="icon-op-btn icon-op-btn--danger" @click="onDeleteQuestion(question)">
                <el-icon><Delete /></el-icon>
              </button>
            </el-tooltip>
          </div>
        </div>

        <div class="q-card__body">
          <div v-if="isChoiceType(question.type)" class="option-list">
            <TransitionGroup name="opt-list" tag="div" class="option-rows-wrap">
              <div v-for="(option, optionIndex) in question.options" :key="option.id" class="option-row">
                <span class="opt-key mono">{{ String.fromCharCode(65 + optionIndex) }}</span>
                <span class="opt-text">{{ option.content }}</span>
                <div class="opt-ops">
                  <el-button link type="primary" size="small" @click="onRenameOption(question, option)">编辑</el-button>
                  <el-button link type="danger" size="small" @click="onDeleteOption(question, option)">删除</el-button>
                </div>
              </div>
            </TransitionGroup>

            <button
              v-if="!typeLocked"
              type="button"
              class="add-opt-btn"
              @click="onAddOption(question)"
            >
              <el-icon><Plus /></el-icon>
              <span>新增选项</span>
            </button>

            <div v-if="question.options.length < MIN_OPTIONS_FOR_PUBLISH" class="opt-warn">
              <el-icon><WarningFilled /></el-icon>
              <span>选择题至少需要 {{ MIN_OPTIONS_FOR_PUBLISH }} 个选项才能发布</span>
            </div>
          </div>

          <div v-else class="text-preview">
            文本作答区（支持最多 500 字输入）
          </div>
        </div>
      </article>
    </TransitionGroup>

    <!-- 批量新增：由按钮处以苹果气泡形式释放卡片 -->
    <MorphBubbleModal
      v-model="batchVisible"
      title="批量添加题目"
      subtitle="一次编排多道单选、多选或填空题"
      width="760px"
      :origin-rect="batchOrigin"
    >
      <TransitionGroup name="opt-list" tag="div" class="batch-scroll">
        <div v-for="(row, index) in batchRows" :key="row._uid" class="batch-card">
          <div class="batch-head">
            <span class="batch-no mono">Q{{ String(index + 1).padStart(2, '0') }}</span>
            <el-select v-model="row.type" style="width: 102px" @change="onBatchTypeChange(row)">
              <el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
            <el-input
              v-model="row.title"
              :maxlength="QUESTION_TITLE_MAX"
              placeholder="请输入题干内容（必填）"
              class="batch-title-input"
            />
            <el-checkbox v-model="row.required">必答</el-checkbox>
            <el-input-number
              v-if="row.type === Q_TYPE_MULTI"
              v-model="row.maxChoice"
              :min="1"
              :max="MAX_OPTIONS_PER_QUESTION"
              placeholder="上限"
              size="small"
              controls-position="right"
              style="width: 90px"
            />
            <el-button
              link
              type="danger"
              :disabled="batchRows.length === 1"
              @click="removeBatchRow(index)"
            >
              移除
            </el-button>
          </div>

          <div v-if="isChoiceType(row.type)" class="batch-options">
            <div v-for="(option, optionIndex) in row.options" :key="optionIndex" class="batch-option">
              <span class="opt-key mono">{{ String.fromCharCode(65 + optionIndex) }}</span>
              <el-input
                v-model="row.options[optionIndex]"
                :maxlength="OPTION_CONTENT_MAX"
                placeholder="输入选项内容"
                size="small"
              />
              <el-button
                link
                type="danger"
                size="small"
                :disabled="row.options.length <= MIN_OPTIONS_FOR_PUBLISH"
                @click="row.options.splice(optionIndex, 1)"
              >
                删除
              </el-button>
            </div>
            <el-button
              link
              type="primary"
              size="small"
              :disabled="row.options.length >= MAX_OPTIONS_PER_QUESTION"
              @click="row.options.push('')"
            >
              + 添加选项
            </el-button>
          </div>
        </div>
      </TransitionGroup>

      <template #footer>
        <div class="batch-footer">
          <el-button @click="addBatchRow">
            <el-icon style="margin-right: 4px"><Plus /></el-icon>
            再加一题
          </el-button>
          <div class="batch-footer-right">
            <el-button @click="batchVisible = false">取消</el-button>
            <el-button type="primary" :loading="batchSaving" @click="onSubmitBatch">
              保存这 {{ batchRows.length }} 道题
            </el-button>
          </div>
        </div>
      </template>
    </MorphBubbleModal>

    <!-- 单题编辑：由编辑按钮释放气泡卡片 -->
    <MorphBubbleModal
      v-model="editVisible"
      title="编辑题目"
      subtitle="调整题干文案、必答属性与多选上限"
      width="520px"
      :origin-rect="editOrigin"
    >
      <el-form label-position="top">
        <el-form-item label="题型">
          <el-select v-model="editForm.type" :disabled="typeLocked" style="width: 100%">
            <el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <p v-if="typeLocked" class="form-hint">{{ lockReason }}，题型不可变更</p>
        </el-form-item>

        <el-form-item label="题干内容" required>
          <el-input
            v-model="editForm.title"
            type="textarea"
            :rows="3"
            :maxlength="QUESTION_TITLE_MAX"
            show-word-limit
          />
        </el-form-item>

        <div class="edit-row-inline">
          <el-form-item label="是否必答">
            <el-switch v-model="editForm.required" />
          </el-form-item>

          <el-form-item v-if="editForm.type === Q_TYPE_MULTI" label="最多可选数量（留空不限）">
            <el-input-number v-model="editForm.maxChoice" :min="1" :max="MAX_OPTIONS_PER_QUESTION" />
          </el-form-item>
        </div>
      </el-form>

      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="onSubmitEdit">保存修改</el-button>
      </template>
    </MorphBubbleModal>
  </div>
</template>

<style scoped>
.studio-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.studio-header__left {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.back-btn {
  appearance: none;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 32px;
  padding: 0 11px;
  margin-top: 2px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border-default);
  background: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  flex-shrink: 0;
  transition: all 150ms var(--ease-out);
}

.back-btn:hover {
  color: var(--text-primary);
  border-color: var(--border-strong);
}

.back-btn:active {
  transform: scale(0.97);
}

.studio-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.studio-heading {
  margin: 0;
  font-size: 20px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.studio-sub {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--text-tertiary);
}

.studio-notice {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 12px 16px;
  border-radius: var(--radius-md);
  font-size: 13px;
  margin-bottom: 16px;
}

.studio-notice--warn {
  background: var(--warning-soft);
  border: 1px solid var(--warning-border);
  color: var(--warning-text);
}

.studio-notice--info {
  background: var(--info-soft);
  border: 1px solid var(--info-border);
  color: var(--info-text);
}

.empty-card {
  padding: 48px 20px;
}

.question-list {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.q-card {
  overflow: hidden;
  transition:
    border-color 220ms var(--ease-out),
    box-shadow 260ms var(--ease-out),
    transform 260ms var(--ease-out);
}

.q-card.is-just-moved {
  border-color: var(--accent);
  box-shadow: var(--ring-accent), var(--shadow-sm);
}

/* Vue TransitionGroup FLIP 换位与增删过渡 */
.flip-list-move {
  transition: transform 280ms var(--ease-out);
}

.flip-list-enter-active {
  transition: opacity 220ms var(--ease-out), transform 240ms var(--ease-out);
}

.flip-list-leave-active {
  transition: opacity 160ms ease-out, transform 180ms ease-out;
}

.flip-list-enter-from {
  opacity: 0;
  transform: translateY(8px) scale(0.985);
}

.flip-list-leave-to {
  opacity: 0;
  transform: scale(0.97);
}

.opt-list-move {
  transition: transform 220ms var(--ease-out);
}

.opt-list-enter-active {
  transition: opacity 190ms var(--ease-out), transform 210ms var(--ease-out);
}

.opt-list-leave-active {
  transition: opacity 140ms ease-out, transform 150ms ease-out;
}

.opt-list-enter-from {
  opacity: 0;
  transform: translateY(-4px) scale(0.98);
}

.opt-list-leave-to {
  opacity: 0;
  transform: scale(0.97);
}

.q-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  padding: 18px 20px 14px;
  border-bottom: 1px solid var(--border-subtle);
}

.q-card__title-wrap {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  min-width: 0;
  flex: 1;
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

.q-title-block {
  min-width: 0;
  flex: 1;
}

.q-title {
  margin: 0;
  font-size: 15px;
  font-weight: 620;
  line-height: 1.45;
  color: var(--text-primary);
  word-break: break-word;
}

.q-tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.q-card__ops {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.icon-op-btn {
  appearance: none;
  width: 30px;
  height: 30px;
  border-radius: var(--radius-xs);
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-secondary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: all 140ms var(--ease-out);
}

.icon-op-btn:hover:not(:disabled) {
  border-color: var(--border-strong);
  background: var(--bg-subtle);
  color: var(--text-primary);
}

.icon-op-btn:active:not(:disabled) {
  transform: scale(0.92);
}

.icon-op-btn--danger:hover:not(:disabled) {
  border-color: var(--danger-border);
  background: var(--danger-soft);
  color: var(--danger);
}

.icon-op-btn:disabled {
  opacity: 0.36;
  cursor: not-allowed;
}

.q-card__body {
  padding: 16px 20px 18px;
}

.option-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.option-rows-wrap {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.option-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 12px;
  border-radius: var(--radius-sm);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
  transition: border-color 140ms var(--ease-out), background-color 140ms var(--ease-out);
}

.option-row:hover {
  border-color: var(--border-default);
  background: #f1f5f9;
}

.opt-key {
  width: 24px;
  height: 24px;
  border-radius: 6px;
  background: var(--bg-surface);
  border: 1px solid var(--border-default);
  color: var(--text-secondary);
  font-size: 11.5px;
  font-weight: 650;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.opt-text {
  flex: 1;
  min-width: 0;
  font-size: 14px;
  color: var(--text-primary);
  word-break: break-word;
}

.opt-ops {
  display: inline-flex;
  gap: 2px;
  flex-shrink: 0;
}

.add-opt-btn {
  appearance: none;
  margin-top: 2px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 36px;
  border-radius: var(--radius-sm);
  border: 1px dashed var(--border-strong);
  background: transparent;
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all 150ms var(--ease-out);
}

.add-opt-btn:hover {
  border-color: var(--accent);
  color: var(--accent);
  background: var(--accent-soft);
}

.add-opt-btn:active {
  transform: scale(0.985);
}

.opt-warn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: 4px;
  font-size: 12.5px;
  color: var(--warning-text);
}

.text-preview {
  padding: 14px 16px;
  border-radius: var(--radius-sm);
  border: 1px dashed var(--border-default);
  background: var(--bg-canvas);
  color: var(--text-tertiary);
  font-size: 13px;
}

/* 批量弹窗 */
.batch-scroll {
  max-height: 62vh;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-right: 4px;
}

.batch-card {
  padding: 14px 16px;
  border-radius: var(--radius-md);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
}

.batch-head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.batch-no {
  font-size: 12px;
  font-weight: 700;
  color: var(--accent-text);
  min-width: 28px;
}

.batch-title-input {
  flex: 1;
  min-width: 180px;
}

.batch-options {
  margin-top: 10px;
  padding-left: 36px;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.batch-option {
  display: flex;
  align-items: center;
  gap: 8px;
}

.batch-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  width: 100%;
}

.batch-footer-right {
  display: flex;
  gap: 8px;
}

.form-hint {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--text-tertiary);
}

.edit-row-inline {
  display: flex;
  align-items: flex-start;
  gap: 28px;
  flex-wrap: wrap;
}
</style>
