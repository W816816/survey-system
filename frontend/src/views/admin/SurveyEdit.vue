<script setup>
// 问卷基本信息编辑（FR-07、DM-08）+ 状态机操作入口（DM-09/DM-10）。
// 状态只由 publish/close/reopen 改，PUT 不带 status（后端 DTO 里也没有该字段，DM-08）。
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { closeSurvey, publishSurvey, reopenSurvey, surveyDetail, updateSurvey } from '@/api/admin'
import { SURVEY_DESC_MAX, SURVEY_STATUS_LABEL, SURVEY_STATUS_TAG, SURVEY_TITLE_MAX } from '@/constants'

const route = useRoute()
const router = useRouter()

const scope = computed(() => (route.path.startsWith('/my-admin') ? 'my' : 'admin'))
const id = computed(() => route.params.id)
const prefix = computed(() => (scope.value === 'my' ? '/my-admin' : '/admin'))

const loading = ref(false)
const saving = ref(false)
const detail = ref(null)
const form = reactive({ title: '', description: '' })

const statusTag = computed(() => SURVEY_STATUS_TAG[detail.value?.status] || 'info')
const statusText = computed(() => SURVEY_STATUS_LABEL[detail.value?.status] || '未知')

async function load() {
  loading.value = true
  try {
    const data = await surveyDetail(scope.value, id.value)
    detail.value = data
    form.title = data.title || ''
    form.description = data.description || ''
  } catch (error) {
    ElMessage.error(error.message || '加载问卷失败')
    // 40401（问卷不存在或不属于自己）留在列表页更有意义
    await router.replace(`${prefix.value}/surveys`)
  } finally {
    loading.value = false
  }
}

async function onSave() {
  if (!form.title.trim()) {
    ElMessage.warning('标题不能为空（DM-08）')
    return
  }
  saving.value = true
  try {
    const data = await updateSurvey(scope.value, id.value, {
      title: form.title.trim(),
      description: form.description.trim(),
    })
    detail.value = data
    ElMessage.success('已保存')
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    saving.value = false
  }
}

// DM-09：不通过时后端返回 40902 且状态不动，这里把校验原因直接显示出来
async function run(action, successText) {
  try {
    detail.value = await action()
    ElMessage.success(successText)
  } catch (error) {
    ElMessage.error(error.message || '操作失败')
  }
}

const onPublish = () => run(() => publishSurvey(scope.value, id.value), '已发布')
const onClose = () => run(() => closeSurvey(scope.value, id.value), '已关闭')
const onReopen = () => run(() => reopenSurvey(scope.value, id.value), '已重新开放')

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <el-page-header class="ph" @back="router.push(`${prefix}/surveys`)">
      <template #content>
        编辑问卷
        <el-tag v-if="detail" :type="statusTag" size="small">{{ statusText }}</el-tag>
      </template>
    </el-page-header>

    <el-alert v-if="detail && detail.status === 0 && !detail.publishable" type="warning" :closable="false"
      class="notice" title="当前不满足发布条件：至少 1 道题，且每个选择题 ≥2 个选项（BR-04、DM-09）" />
    <el-alert v-if="detail && detail.typeLocked" type="info" :closable="false" class="notice"
      title="题目已锁定（已发布/已关闭或有答卷）：不能加题、调顺序、改题型，只能改文案或删除走逻辑删除（DM-12、§4.3）" />

    <el-descriptions v-if="detail" class="meta" :column="2" border size="small">
      <el-descriptions-item label="问卷 ID">{{ detail.id }}</el-descriptions-item>
      <el-descriptions-item label="创建人">{{ detail.creatorName || '-' }}</el-descriptions-item>
      <el-descriptions-item label="题目数">{{ detail.questionCount }}</el-descriptions-item>
      <el-descriptions-item label="答卷数">{{ detail.sheetCount }}</el-descriptions-item>
      <el-descriptions-item label="创建时间">{{ detail.createTime || '-' }}</el-descriptions-item>
      <el-descriptions-item label="更新时间">{{ detail.updateTime || '-' }}</el-descriptions-item>
    </el-descriptions>

    <el-form class="form" label-width="52px" @submit.prevent="onSave">
      <el-form-item label="标题" required>
        <el-input v-model="form.title" :maxlength="SURVEY_TITLE_MAX" show-word-limit />
      </el-form-item>
      <el-form-item label="描述">
        <el-input v-model="form.description" type="textarea" :rows="4" :maxlength="SURVEY_DESC_MAX" show-word-limit />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
        <el-button @click="router.push(`${prefix}/surveys/${id}/questions`)">题目编辑</el-button>
        <el-button @click="router.push(`${prefix}/surveys/${id}/stat`)">统计结果</el-button>
        <el-button v-if="detail && detail.status === 0" type="success" @click="onPublish">发布</el-button>
        <el-button v-if="detail && detail.status === 1" type="warning" @click="onClose">关闭</el-button>
        <el-button v-if="detail && detail.status === 2" type="success" @click="onReopen">重新开放</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<style scoped>
.ph {
  margin-bottom: 12px;
}

.notice {
  margin-bottom: 12px;
}

.meta {
  margin-bottom: 16px;
}

.form {
  max-width: 640px;
}
</style>
