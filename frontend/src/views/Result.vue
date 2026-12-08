<script setup>
// 提交结果 / 单份答卷回看（M3、DM-07 配套）：GET /api/answers/{sheetId}，只读。
// 口径：必须是本人答卷，非本人后端 404（不泄露存在性，§6.1 M3）；
// 选项按 sort_order 还原并标出 chosen，填空题显示原文（§4.3：逻辑删除的题与选项仍还原）。
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { sheetDetail } from '@/api/survey'
import FrontBar from '@/components/FrontBar.vue'
import { optionLabel, Q_TYPE_LABEL, Q_TYPE_MULTI, Q_TYPE_TEXT } from '@/constants'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const detail = ref(null)

function typeLabel(type) {
  return Q_TYPE_LABEL[type] || '未知题型'
}

/** §4.8：耗时秒数转「X 分 Y 秒」；NULL 显示「未记录」（越界耗时后端存 NULL）。 */
function durationText(seconds) {
  if (seconds == null) {
    return '未记录'
  }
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
  <div class="front">
    <FrontBar back />
    <el-main v-loading="loading" class="body">
      <el-empty v-if="!loading && !detail" description="答卷不存在或无权查看（40401）">
        <el-button type="primary" @click="router.push('/')">返回问卷列表</el-button>
        <el-button @click="router.push('/my')">我的答卷</el-button>
      </el-empty>
      <template v-else-if="detail">
        <el-result icon="success" title="提交成功" :sub-title="`提交时间 ${detail.submitTime} · 用时 ${durationText(detail.durationSec)}`" />
        <h2 class="title">{{ detail.survey.title }}</h2>
        <p v-if="detail.survey.description" class="desc">{{ detail.survey.description }}</p>
        <p class="meta">共 {{ detail.answers.length }} 题 · 只读回看，不可修改（BR-11）</p>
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
        <div class="actions">
          <el-button type="primary" @click="router.push('/')">返回问卷列表</el-button>
          <el-button @click="router.push('/my')">我的答卷</el-button>
        </div>
      </template>
    </el-main>
  </div>
</template>

<style scoped>
.body {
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

.text {
  margin: 0;
  color: #303133;
  white-space: pre-wrap;
  word-break: break-word;
}

.option {
  display: flex;
  margin-bottom: 6px;
}

.actions {
  display: flex;
  gap: 12px;
  margin: 16px 0 32px;
}
</style>
