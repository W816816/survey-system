<script setup>
// 问卷详情 + 答题页渲染（FR-03、FR-04；DM-03，提交逻辑属第 4 步）。
// 口径：
//  - 题目/选项按 sort_order 升序呈现，单选 radio、多选 checkbox、填空 textarea（FR-04）；
//  - 多选题显示「最多选 N 项」，达上限后其余选项置灰（§1.4、评审项 L3），服务端仍全量校验；
//  - 已提交过 → 直接跳 /result/:sheetId 只读回看（DM-03、BR-11）；
//  - 游客可浏览不可作答（§8.2a、BR-05）：提交入口换成「登录后作答」，跳 /login?redirect= 回跳（FR-18）。
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { submitAnswers, surveyDetail } from '@/api/survey'
import FrontBar from '@/components/FrontBar.vue'
import { isLogged } from '@/stores/session'
import { optionLabel, Q_TYPE_LABEL, Q_TYPE_MULTI, Q_TYPE_SINGLE, Q_TYPE_TEXT, TEXT_ANSWER_MAX } from '@/constants'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const detail = ref(null)
const submitTip = ref('')
const submitting = ref(false)
// answers[questionId]：单选/填空存标量，多选存数组（与第 4 步 SubmitAnswerDTO 同形）
const answers = reactive({})
// 作答开始时间：提交时按 §4.8 口径算 durationSec（0~86400 之外后端存 NULL，不挡提交）
let startedAt = 0

const surveyId = computed(() => route.params.id)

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
  } catch (error) {
    ElMessage.error(error.message || '加载问卷失败')
    detail.value = null
  } finally {
    loading.value = false
  }
}

/** 多选题是否已达上限（max_choice 为 NULL 表示不限，BR-08）。 */
function isMultiFull(question) {
  if (question.type !== Q_TYPE_MULTI) {
    return false
  }
  const limit = question.maxChoice
  if (limit == null || limit <= 0) {
    return false
  }
  const picked = answers[question.id] || []
  return picked.length >= limit
}

/** 未选中的选项在达上限后置灰；已选中的保持可取消。 */
function isOptionDisabled(question, optionId) {
  if (question.type !== Q_TYPE_MULTI) {
    return false
  }
  const picked = answers[question.id] || []
  return !picked.includes(optionId) && isMultiFull(question)
}

function multiHint(question) {
  const limit = question.maxChoice
  if (limit == null || limit <= 0) {
    return '可多选'
  }
  return `最多选 ${limit} 项`
}

function typeLabel(type) {
  return Q_TYPE_LABEL[type] || '未知题型'
}

function requireLoginToAnswer() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}

/** 滚动定位到指定题目（DM-04「按 questionId 定位首错」）。 */
function scrollToQuestion(questionId) {
  const target = document.querySelector(`[data-question-id="${questionId}"]`)
  if (target) {
    target.scrollIntoView({ behavior: 'smooth', block: 'center' })
    target.classList.add('q-error')
    setTimeout(() => target.classList.remove('q-error'), 1600)
  }
}

// 前端预校验只做体验层（必填/多选超限），服务端仍全量校验（DM-04）。
function precheck() {
  const questions = detail.value?.questions || []
  for (let index = 0; index < questions.length; index += 1) {
    const question = questions[index]
    const value = answers[question.id]
    const empty = question.type === Q_TYPE_MULTI ? !value || value.length === 0 : !String(value || '').trim()
    if (question.required && empty) {
      return { message: `第 ${index + 1} 题必答（BR-07）`, questionId: question.id }
    }
    if (question.type === Q_TYPE_MULTI && question.maxChoice > 0 && value && value.length > question.maxChoice) {
      return { message: `第 ${index + 1} 题最多选 ${question.maxChoice} 项（BR-08）`, questionId: question.id }
    }
  }
  return null
}

/** 组装提交体：多选题带 optionIds，单选题带单元素 optionIds，填空题带 textValue。 */
function buildPayload() {
  const questions = detail.value?.questions || []
  return {
    answers: questions.map((question) => {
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
    scrollToQuestion(problem.questionId)
    return
  }
  submitTip.value = ''
  submitting.value = true
  try {
    const result = await submitAnswers(surveyId.value, buildPayload())
    ElMessage.success('提交成功')
    await router.replace(`/result/${result.sheetId}`)
  } catch (error) {
    // 40901：已提交过（DM-05）——直接回看原答卷，不去猜 sheetId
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
    // 40001：服务端校验失败，data 为出错题的 questionId，滚动定位（DM-04）
    if (error && error.code === 40001 && error.data) {
      scrollToQuestion(error.data)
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
  <div class="front">
    <FrontBar back />
    <el-main v-loading="loading" class="answer">
      <el-empty v-if="!loading && !detail" description="问卷不存在或未发布（40401）">
        <el-button type="primary" @click="router.push('/')">返回问卷列表</el-button>
      </el-empty>
      <template v-else-if="detail">
        <h2 class="title">{{ detail.survey.title }}</h2>
        <p v-if="detail.survey.description" class="desc">{{ detail.survey.description }}</p>
        <p class="meta">共 {{ detail.questions.length }} 题 · 带 * 为必答（BR-07）</p>
        <el-card
          v-for="(question, index) in detail.questions"
          :key="question.id"
          class="q"
          shadow="never"
          :data-question-id="question.id"
        >
          <div class="q-title">
            <span v-if="question.required" class="star">*</span>
            <span class="no">{{ index + 1 }}.</span>
            {{ question.title }}
            <el-tag size="small" effect="plain">{{ typeLabel(question.type) }}</el-tag>
            <span v-if="question.type === Q_TYPE_MULTI" class="hint">{{ multiHint(question) }}</span>
          </div>
          <el-radio-group v-if="question.type === Q_TYPE_SINGLE" v-model="answers[question.id]">
            <el-radio v-for="(option, i) in question.options" :key="option.id" :value="option.id">
              {{ optionLabel(i) }}. {{ option.content }}
            </el-radio>
          </el-radio-group>
          <el-checkbox-group v-else-if="question.type === Q_TYPE_MULTI" v-model="answers[question.id]">
            <el-checkbox
              v-for="(option, i) in question.options"
              :key="option.id"
              :value="option.id"
              :disabled="isOptionDisabled(question, option.id)"
            >
              {{ optionLabel(i) }}. {{ option.content }}
            </el-checkbox>
          </el-checkbox-group>
          <el-input
            v-else-if="question.type === Q_TYPE_TEXT"
            v-model="answers[question.id]"
            type="textarea"
            :rows="3"
            :maxlength="TEXT_ANSWER_MAX"
            show-word-limit
            :placeholder="`最多 ${TEXT_ANSWER_MAX} 字（方案 §4.5）`"
          />
          <el-empty v-else description="该题题型无法识别，请联系管理员" :image-size="60" />
        </el-card>
        <div class="actions">
          <el-button v-if="!isLogged()" type="primary" @click="requireLoginToAnswer">登录后作答</el-button>
          <template v-else>
            <el-button type="primary" :loading="submitting" @click="onSubmit">提交答卷</el-button>
            <span class="tip">{{ submitTip || '提交前会做必填与多选超限预校验；服务端仍全量校验（DM-04）' }}</span>
          </template>
        </div>
      </template>
    </el-main>
  </div>
</template>

<style scoped>
.answer {
  max-width: 860px;
  margin: 0 auto;
  width: 100%;
}

.title {
  margin: 8px 0 4px;
  font-size: 20px;
}

.desc {
  margin: 0;
  color: #606266;
  font-size: 13px;
}

.meta {
  margin: 8px 0 16px;
  color: #909399;
  font-size: 12px;
}

.q {
  margin-bottom: 12px;
}

.q-title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 12px;
  font-weight: 600;
}

.star {
  color: #f56c6c;
}

.hint {
  color: #909399;
  font-size: 12px;
  font-weight: 400;
}

.actions {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 16px 0 32px;
}

.tip {
  color: #909399;
  font-size: 12px;
}

.q-error {
  box-shadow: 0 0 0 2px #f56c6c inset;
  transition: box-shadow 0.3s ease;
}

:deep(.el-radio),
:deep(.el-checkbox) {
  display: flex;
  margin-bottom: 6px;
}
</style>
