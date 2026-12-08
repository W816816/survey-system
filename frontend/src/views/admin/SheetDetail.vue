<script setup>
// 管理端答卷详情（FR-13；DM-13）：按 question.sort_order + option.sort_order 还原文案，
// 含逻辑删除的题与选项（§4.3 历史答卷仍可还原）。
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { adminSheetDetail } from '@/api/admin'
import { optionLabel, Q_TYPE_LABEL, Q_TYPE_MULTI, Q_TYPE_TEXT } from '@/constants'

const route = useRoute()
const router = useRouter()

const scope = computed(() => (route.path.startsWith('/my-admin') ? 'my' : 'admin'))
const loading = ref(false)
const detail = ref(null)

function typeLabel(type) {
  return Q_TYPE_LABEL[type] || '未知题型'
}

/** §4.8：显示「1分36秒」；NULL 显示「—」。 */
function durationText(seconds) {
  if (seconds == null) {
    return '—'
  }
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  return minutes > 0 ? `${minutes}分${rest}秒` : `${rest}秒`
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
  <div v-loading="loading" class="page">
    <el-page-header content="答卷详情" @back="router.back()" />
    <el-empty v-if="!loading && !detail" description="答卷不存在（40401）" />
    <template v-else-if="detail">
      <el-descriptions :column="2" border class="meta">
        <el-descriptions-item label="答卷ID">{{ detail.sheetId }}</el-descriptions-item>
        <el-descriptions-item label="问卷">{{ detail.surveyTitle }}</el-descriptions-item>
        <el-descriptions-item label="提交人">{{ detail.submitterName }}</el-descriptions-item>
        <el-descriptions-item label="提交时间">{{ detail.submitTime }}</el-descriptions-item>
        <el-descriptions-item label="耗时">{{ durationText(detail.durationSec) }}</el-descriptions-item>
      </el-descriptions>
      <el-card v-for="(answer, index) in detail.answers" :key="answer.questionId" class="q" shadow="never">
        <div class="q-title">
          <span class="no">{{ index + 1 }}.</span>
          {{ answer.title }}
          <el-tag size="small" effect="plain">{{ typeLabel(answer.type) }}</el-tag>
        </div>
        <template v-if="answer.type === Q_TYPE_TEXT">
          <p class="text">{{ answer.textValue || '未填写' }}</p>
        </template>
        <template v-else>
          <div v-for="(option, i) in answer.options" :key="option.id" class="option">
            <el-checkbox v-if="answer.type === Q_TYPE_MULTI" :model-value="option.chosen" disabled>
              {{ optionLabel(i) }}. {{ option.content }}
            </el-checkbox>
            <el-radio v-else :model-value="option.chosen ? option.id : null" :value="option.id" disabled>
              {{ optionLabel(i) }}. {{ option.content }}
            </el-radio>
          </div>
        </template>
      </el-card>
    </template>
  </div>
</template>

<style scoped>
.page {
  padding: 8px;
}

.meta {
  margin: 12px 0 16px;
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

.text {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
}

.option {
  display: flex;
  margin-bottom: 6px;
}
</style>
