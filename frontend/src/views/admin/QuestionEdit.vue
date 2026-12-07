<script setup>
// 题目编辑（FR-10~FR-12、DM-11/DM-12）：批量新增、上下移、改题干与选项、删除。
//
// §4.3 的规则在这里体现为界面约束（H1 修订）：
//   1) typeLocked 由服务端算好 = 已离开草稿（需求书 §4.3「已发布：题目锁定」）或有答卷（FR-12/BR-10）。
//      锁定后加题 / 加选项 / 移序 / 改题型全部置灰，只能改题干与选项文案，删除走逻辑删除；
//   2) 仍是草稿且无答卷 → 结构可自由改、可物理删除，剩余题号由服务端整批重排为 1..N（DM-11）；
//   3) 置灰只是体验，服务端每个写接口都会重跑同一判定（直接调接口一样被拒）；
//   4) 选项增删改后统一用接口返回的题目列表刷新，避免本地序号与库里 sort_order 漂移。
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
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
  SURVEY_STATUS_LABEL,
  SURVEY_STATUS_TAG,
  isChoiceType,
} from '@/constants'

const route = useRoute()
const router = useRouter()

const scope = computed(() => (route.path.startsWith('/my-admin') ? 'my' : 'admin'))
const surveyId = computed(() => route.params.id)
const prefix = computed(() => (scope.value === 'my' ? '/my-admin' : '/admin'))

const loading = ref(false)
const survey = ref(null)
const questions = ref([])

// 批量新增抽屉：一次填多题，提交走单事务（DM-11，一条不合法整批回滚）
const batchVisible = ref(false)
const batchSaving = ref(false)
const batchRows = ref([])

// 单题编辑弹窗
const editVisible = ref(false)
const editSaving = ref(false)
const editForm = reactive({ id: null, type: Q_TYPE_SINGLE, title: '', required: true, maxChoice: null })

const typeOptions = [
  { value: Q_TYPE_SINGLE, label: Q_TYPE_LABEL[Q_TYPE_SINGLE] },
  { value: Q_TYPE_MULTI, label: Q_TYPE_LABEL[Q_TYPE_MULTI] },
  { value: Q_TYPE_TEXT, label: Q_TYPE_LABEL[Q_TYPE_TEXT] },
]

const statusTag = computed(() => SURVEY_STATUS_TAG[survey.value?.status] || 'info')
const statusText = computed(() => SURVEY_STATUS_LABEL[survey.value?.status] || '未知')
const typeLocked = computed(() => Boolean(survey.value?.typeLocked))
// 锁定原因不同，提示文案不同：已发布/已关闭是状态锁，草稿但有答卷是 BR-10 的引用保护
const lockReason = computed(() => (Number(survey.value?.status) !== 0
  ? `问卷${statusText.value}，题目已锁定（需求书 §4.3）`
  : `该问卷已有 ${survey.value?.sheetCount ?? 0} 份答卷，题型已锁定（BR-10）`))

const newQuestion = () => ({ type: Q_TYPE_SINGLE, title: '', required: true, maxChoice: null, options: ['', ''] })

async function load() {
  loading.value = true
  try {
    const [detail, list] = await Promise.all([surveyDetail(scope.value, surveyId.value), listQuestions(scope.value, surveyId.value)])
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

function openBatch() {
  batchRows.value = [newQuestion()]
  batchVisible.value = true
}

function addBatchRow() {
  if (batchRows.value.length >= 50) {
    ElMessage.warning('一次最多添加 50 题（方案 §3 的量级约定）')
    return
  }
  batchRows.value.push(newQuestion())
}

function removeBatchRow(index) {
  batchRows.value.splice(index, 1)
}

function onBatchTypeChange(row) {
  // 填空题没有选项；选择题至少留两个空位（BR-04）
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
    ElMessage.warning('至少添加 1 道题')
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
        ElMessage.warning(`第 ${index + 1} 题至少需要 ${MIN_OPTIONS_FOR_PUBLISH} 个选项（BR-04）`)
        return false
      }
    }
    if (row.type === Q_TYPE_MULTI && row.maxChoice) {
      const total = row.options.filter((text) => text.trim()).length
      if (Number(row.maxChoice) > total) {
        ElMessage.warning(`第 ${index + 1} 题多选上限不能大于选项数（BR-08）`)
        return false
      }
    }
  }
  return true
}

async function onSubmitBatch() {
  if (!validateBatch()) {
    return
  }
  batchSaving.value = true
  try {
    const created = await batchAddQuestions(scope.value, surveyId.value, batchRows.value.map(batchPayload))
    ElMessage.success(`已添加 ${created.count} 道题`)
    batchVisible.value = false
    questions.value = await listQuestions(scope.value, surveyId.value)
    survey.value = await surveyDetail(scope.value, surveyId.value)
  } catch (error) {
    // 后端整批回滚，不会出现「加了一半」
    ElMessage.error(error.message || '批量添加失败，已整批回滚')
  } finally {
    batchSaving.value = false
  }
}

/* ---------------- 单题编辑 ---------------- */

function openEdit(question) {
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
    ElMessage.success('已保存题目')
    survey.value = await surveyDetail(scope.value, surveyId.value)
  } catch (error) {
    ElMessage.error(error.message || '保存失败（有答卷时题型不可改）')
  } finally {
    editSaving.value = false
  }
}

async function onMove(question, dir) {
  try {
    questions.value = await moveQuestion(scope.value, question.id, dir)
  } catch (error) {
    ElMessage.error(error.message || '移动失败')
  }
}

/** DM-12/§4.3：有答卷 → 逻辑删除（历史答卷仍能按 ID 还原）；无答卷 → 物理删除。 */
async function onDeleteQuestion(question) {
  try {
    await ElMessageBox.confirm(
      `删除第 ${question.sortOrder} 题「${question.title}」？${typeLocked.value
        ? `${lockReason.value}，将做逻辑删除，历史答卷仍可还原（§4.3）。`
        : '该问卷是草稿且无答卷，将直接物理删除。'}`,
      '删除题目',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch (error) {
    return
  }
  try {
    const result = await deleteQuestion(scope.value, question.id)
    ElMessage.success(result.softDeleted ? '已逻辑删除（历史答卷保留）' : '已删除并重排序号')
    questions.value = await listQuestions(scope.value, surveyId.value)
    survey.value = await surveyDetail(scope.value, surveyId.value)
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

/* ---------------- 选项 ---------------- */

async function onAddOption(question) {
  if (question.options.length >= MAX_OPTIONS_PER_QUESTION) {
    ElMessage.warning(`单题最多 ${MAX_OPTIONS_PER_QUESTION} 个选项`)
    return
  }
  if (typeLocked.value) {
    ElMessage.warning(`${lockReason.value}，不能新增选项`)
    return
  }
  try {
    const { value } = await ElMessageBox.prompt('输入选项内容（A/B/C/D 由顺序决定）', '新增选项', {
      inputValidator: (text) => (text && text.trim() ? true : '选项内容不能为空'),
      inputMaxLength: OPTION_CONTENT_MAX,
      confirmButtonText: '添加',
      cancelButtonText: '取消',
    })
    questions.value = await addOption(scope.value, question.id, value.trim())
  } catch (error) {
    if (error !== 'cancel' && error?.message) {
      ElMessage.error(error.message)
    }
  }
}

async function onRenameOption(question, option) {
  const before = option.content
  try {
    const { value } = await ElMessageBox.prompt('修改选项文案', '编辑选项', {
      inputValue: before,
      inputValidator: (text) => (text && text.trim() ? true : '选项内容不能为空'),
      inputMaxLength: OPTION_CONTENT_MAX,
      confirmButtonText: '保存',
      cancelButtonText: '取消',
    })
    questions.value = await updateOption(scope.value, option.id, value.trim())
  } catch (error) {
    if (error !== 'cancel' && error?.message) {
      ElMessage.error(error.message)
    }
  }
}

async function onDeleteOption(question, option) {
  try {
    await ElMessageBox.confirm(
      `删除选项「${option.content}」？${typeLocked.value ? `${lockReason.value}，选项做逻辑删除。` : ''}`,
      '删除选项',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch (error) {
    return
  }
  try {
    questions.value = await deleteOption(scope.value, option.id)
    ElMessage.success('已删除选项')
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <el-page-header class="ph" @back="router.push(`${prefix}/surveys/${surveyId}`)">
      <template #content>
        题目编辑
        <el-tag v-if="survey" :type="statusTag" size="small">{{ statusText }}</el-tag>
      </template>
    </el-page-header>
    <p v-if="survey" class="sub">
      {{ survey.title }} ｜ 共 {{ questions.length }} 题 ｜ 答卷 {{ survey.sheetCount }} 份
    </p>

    <el-alert v-if="typeLocked" type="warning" :closable="false" class="notice"
      :title="`${lockReason}：不能加题 / 加选项 / 调顺序 / 改题型，只能改题干与选项文案；删除走逻辑删除（DM-12、§4.3）`" />
    <el-alert v-else-if="survey && survey.status === 0" type="info" :closable="false" class="notice"
      title="草稿：题目可自由增删改。发布前需至少 1 题、每个选择题 ≥2 个选项（BR-04、DM-09）" />

    <div class="toolbar">
      <el-button type="primary" :disabled="typeLocked" @click="openBatch">批量添加题目</el-button>
      <span class="tip">排序由服务端整批重排为 1..N，无空号（DM-11）</span>
    </div>

    <el-empty v-if="!loading && questions.length === 0" description="还没有题目，先批量添加" />

    <el-card v-for="(question, index) in questions" :key="question.id" class="question" shadow="never">
      <template #header>
        <div class="qhead">
          <span class="qtitle">
            {{ index + 1 }}. {{ question.title }}
            <el-tag size="small" effect="plain">{{ Q_TYPE_LABEL[question.type] }}</el-tag>
            <el-tag v-if="question.required" size="small" type="danger" effect="plain">必答</el-tag>
            <el-tag v-if="question.maxChoice" size="small" type="warning" effect="plain">
              最多选 {{ question.maxChoice }} 项
            </el-tag>
          </span>
          <span class="qops">
            <el-button link :disabled="typeLocked || index === 0" @click="onMove(question, 'up')">上移</el-button>
            <el-button link :disabled="typeLocked || index === questions.length - 1" @click="onMove(question, 'down')">下移</el-button>
            <el-button link type="primary" @click="openEdit(question)">编辑</el-button>
            <el-button link type="danger" @click="onDeleteQuestion(question)">删除</el-button>
          </span>
        </div>
      </template>

      <div v-if="isChoiceType(question.type)" class="options">
        <div v-for="(option, optionIndex) in question.options" :key="option.id" class="option">
          <span class="label">{{ String.fromCharCode(65 + optionIndex) }}</span>
          <span class="content">{{ option.content }}</span>
          <el-button link type="primary" size="small" @click="onRenameOption(question, option)">改文案</el-button>
          <el-button link type="danger" size="small" @click="onDeleteOption(question, option)">删</el-button>
        </div>
        <el-button link type="primary" size="small" :disabled="typeLocked" @click="onAddOption(question)">
          + 新增选项
        </el-button>
        <p v-if="question.options.length < MIN_OPTIONS_FOR_PUBLISH" class="warn">
          选择题至少 {{ MIN_OPTIONS_FOR_PUBLISH }} 个选项才能发布（BR-04）
        </p>
      </div>
      <div v-else class="options">
        <span class="fill-hint">填空题：作答时输入文本，上限 500 字（§4.5）</span>
      </div>
    </el-card>

    <!-- 批量新增 -->
    <el-dialog v-model="batchVisible" title="批量添加题目" width="760px" top="6vh">
      <div v-for="(row, index) in batchRows" :key="index" class="batch-row">
        <div class="batch-line">
          <span class="batch-index">{{ index + 1 }}</span>
          <el-select v-model="row.type" style="width: 96px" @change="onBatchTypeChange(row)">
            <el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-input v-model="row.title" :maxlength="QUESTION_TITLE_MAX" placeholder="题干（必填）" />
          <el-checkbox v-model="row.required">必答</el-checkbox>
          <el-input-number v-if="row.type === Q_TYPE_MULTI" v-model="row.maxChoice" :min="1" :max="MAX_OPTIONS_PER_QUESTION"
            placeholder="上限" size="small" controls-position="right" style="width: 96px" />
          <el-button link type="danger" :disabled="batchRows.length === 1" @click="removeBatchRow(index)">移除</el-button>
        </div>
        <div v-if="isChoiceType(row.type)" class="batch-options">
          <div v-for="(option, optionIndex) in row.options" :key="optionIndex" class="batch-option">
            <span class="label">{{ String.fromCharCode(65 + optionIndex) }}</span>
            <el-input v-model="row.options[optionIndex]" :maxlength="OPTION_CONTENT_MAX" placeholder="选项内容"
              size="small" />
            <el-button link type="danger" size="small" :disabled="row.options.length <= MIN_OPTIONS_FOR_PUBLISH"
              @click="row.options.splice(optionIndex, 1)">删</el-button>
          </div>
          <el-button link type="primary" size="small"
            :disabled="row.options.length >= MAX_OPTIONS_PER_QUESTION" @click="row.options.push('')">
            + 添加选项
          </el-button>
        </div>
      </div>
      <template #footer>
        <el-button @click="addBatchRow">再加一题</el-button>
        <el-button @click="batchVisible = false">取消</el-button>
        <el-button type="primary" :loading="batchSaving" @click="onSubmitBatch">提交（单事务）</el-button>
      </template>
    </el-dialog>

    <!-- 单题编辑 -->
    <el-dialog v-model="editVisible" title="编辑题目" width="520px">
      <el-form label-width="72px">
        <el-form-item label="题型">
          <el-select v-model="editForm.type" :disabled="typeLocked" style="width: 100%">
            <el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <p v-if="typeLocked" class="hint">{{ lockReason }}，题型锁定（DM-12、§4.3）</p>
        </el-form-item>
        <el-form-item label="题干" required>
          <el-input v-model="editForm.title" type="textarea" :rows="3" :maxlength="QUESTION_TITLE_MAX" show-word-limit />
        </el-form-item>
        <el-form-item label="必答">
          <el-switch v-model="editForm.required" />
        </el-form-item>
        <el-form-item v-if="editForm.type === Q_TYPE_MULTI" label="多选上限">
          <el-input-number v-model="editForm.maxChoice" :min="1" :max="MAX_OPTIONS_PER_QUESTION" />
          <span class="hint">留空表示不限（BR-08）</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="onSubmitEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.ph {
  margin-bottom: 8px;
}

.sub {
  margin: 0 0 12px;
  color: #606266;
  font-size: 13px;
}

.notice {
  margin-bottom: 12px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.tip {
  color: #909399;
  font-size: 12px;
}

.question {
  margin-bottom: 12px;
}

.qhead {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.qtitle {
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.options {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.option {
  display: flex;
  align-items: center;
  gap: 8px;
}

.label {
  width: 18px;
  color: #909399;
  font-size: 13px;
}

.content {
  flex: 1;
  min-width: 0;
  font-size: 14px;
}

.warn {
  margin: 4px 0 0;
  color: #e6a23c;
  font-size: 12px;
}

.fill-hint {
  color: #909399;
  font-size: 13px;
}

.batch-row {
  border: 1px solid #ebeef5;
  border-radius: 4px;
  padding: 10px;
  margin-bottom: 10px;
}

.batch-line {
  display: flex;
  align-items: center;
  gap: 8px;
}

.batch-index {
  width: 20px;
  color: #909399;
}

.batch-options {
  margin-top: 8px;
  padding-left: 28px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.batch-option {
  display: flex;
  align-items: center;
  gap: 8px;
}

.hint {
  margin: 0 0 0 8px;
  color: #909399;
  font-size: 12px;
}
</style>
