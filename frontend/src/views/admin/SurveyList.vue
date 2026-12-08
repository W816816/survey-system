<script setup>
// 管理端问卷列表（FR-07、DM-08~DM-10）：含草稿在内的全部状态，可按状态/标题关键字过滤。
// 数据范围由路由前缀决定（§4.1）：/admin/** 走 ADMIN 全量，/my-admin/** 只出自己的问卷。
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  closeSurvey,
  createSurvey,
  deleteSurvey,
  listSurveys,
  publishSurvey,
  reopenSurvey,
} from '@/api/admin'
import { SURVEY_STATUS_LABEL, SURVEY_STATUS_TAG, SURVEY_DESC_MAX, SURVEY_TITLE_MAX } from '@/constants'

const route = useRoute()
const router = useRouter()

const scope = computed(() => (route.path.startsWith('/my-admin') ? 'my' : 'admin'))
const isMy = computed(() => scope.value === 'my')

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const filters = reactive({ status: '', keyword: '' })

const creating = ref(false)
const createVisible = ref(false)
const createForm = reactive({ title: '', description: '' })

const statusTag = (status) => SURVEY_STATUS_TAG[status] || 'info'
const statusText = (status) => SURVEY_STATUS_LABEL[status] || '未知'

async function load() {
  loading.value = true
  try {
    const data = await listSurveys(scope.value, {
      status: filters.status === '' ? null : filters.status,
      keyword: filters.keyword,
      page: page.value,
      size: size.value,
    })
    rows.value = data.list || []
    total.value = Number(data.total || 0)
  } catch (error) {
    ElMessage.error(error.message || '加载问卷列表失败')
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function onPage(next) {
  page.value = next
  load()
}

function onSizeChange(next) {
  size.value = next
  page.value = 1
  load()
}

async function onCreate() {
  // 前端只做体验层预校验，标题 trim 后必填与 ≤100 由服务端把关（DM-08）
  if (!createForm.title.trim()) {
    ElMessage.warning('标题不能为空')
    return
  }
  creating.value = true
  try {
    const created = await createSurvey(scope.value, {
      title: createForm.title.trim(),
      description: createForm.description.trim(),
    })
    ElMessage.success('已创建草稿')
    createForm.title = ''
    createForm.description = ''
    createVisible.value = false
    // 新建后直接进编辑页，省一次「找自己刚建的卷」
    await router.push(`${isMy.value ? '/my-admin' : '/admin'}/surveys/${created.id}`)
  } catch (error) {
    ElMessage.error(error.message || '创建失败')
  } finally {
    creating.value = false
  }
}

function openEdit(row) {
  router.push(`${isMy.value ? '/my-admin' : '/admin'}/surveys/${row.id}`)
}

function openQuestions(row) {
  router.push(`${isMy.value ? '/my-admin' : '/admin'}/surveys/${row.id}/questions`)
}

function openStat(row) {
  router.push(`${isMy.value ? '/my-admin' : '/admin'}/surveys/${row.id}/stat`)
}

/** DM-09：发布失败（无题/选择题选项不足）后端返回 40902，问卷保持草稿，这里把原因透出来。 */
async function onPublish(row) {
  try {
    await publishSurvey(scope.value, row.id)
    ElMessage.success('已发布')
  } catch (error) {
    ElMessage.error(error.message || '发布校验未通过，问卷仍为草稿')
  } finally {
    load()
  }
}

async function onClose(row) {
  try {
    await closeSurvey(scope.value, row.id)
    ElMessage.success('已关闭，前台不再可答')
  } catch (error) {
    ElMessage.error(error.message || '关闭失败')
  } finally {
    load()
  }
}

async function onReopen(row) {
  try {
    await reopenSurvey(scope.value, row.id)
    ElMessage.success('已重新开放')
  } catch (error) {
    ElMessage.error(error.message || '重新开放失败')
  } finally {
    load()
  }
}

/** FR-09/DM-10：删除是逻辑删除。已有答卷时二次确认，避免误删正在收集的数据。 */
async function onDelete(row) {
  const hasSheets = row.sheetCount > 0
  try {
    await ElMessageBox.confirm(
      hasSheets
        ? `「${row.title}」已有 ${row.sheetCount} 份答卷。删除为逻辑删除，答卷历史仍会保留但问卷不再可见，确定删除？`
        : `确定删除问卷「${row.title}」？`,
      '删除问卷',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch (error) {
    return
  }
  try {
    await deleteSurvey(scope.value, row.id)
    ElMessage.success('已删除')
    load()
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <div class="head">
      <h2 class="title">{{ isMy ? '我的问卷' : '问卷管理' }}</h2>
      <el-button type="primary" @click="createVisible = true">新建问卷</el-button>
    </div>
    <p class="sub">
      {{ isMy ? '只显示我创建的问卷（§4.1 归属校验）。' : '管理员可管理全部问卷。' }}
      删除为逻辑删除，历史答卷保留（FR-09、FR-12）。
    </p>

    <el-form class="filters" inline @submit.prevent="search">
      <el-form-item label="状态">
        <el-select v-model="filters.status" placeholder="全部" clearable style="width: 120px" @change="search">
          <el-option label="全部" value="" />
          <el-option label="草稿" :value="0" />
          <el-option label="已发布" :value="1" />
          <el-option label="已关闭" :value="2" />
        </el-select>
      </el-form-item>
      <el-form-item label="标题">
        <el-input v-model="filters.keyword" placeholder="关键字（% 与 _ 按字面匹配）" clearable style="width: 220px"
          @keyup.enter="search" @clear="search" />
      </el-form-item>
      <el-form-item>
        <el-button @click="search">查询</el-button>
      </el-form-item>
    </el-form>

    <el-table :data="rows" border stripe>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="statusTag(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column v-if="!isMy" prop="creatorName" label="创建人" width="110" />
      <el-table-column prop="questionCount" label="题目" width="70" align="center" />
      <el-table-column prop="sheetCount" label="答卷" width="70" align="center" />
      <el-table-column label="操作" min-width="300">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="primary" @click="openQuestions(row)">题目</el-button>
          <el-button link type="primary" @click="openStat(row)">统计</el-button>
          <el-button v-if="row.status === 0" link type="success" @click="onPublish(row)">发布</el-button>
          <el-button v-if="row.status === 1" link type="warning" @click="onClose(row)">关闭</el-button>
          <el-button v-if="row.status === 2" link type="success" @click="onReopen(row)">重新开放</el-button>
          <el-button link type="danger" @click="onDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination class="pager" layout="total, sizes, prev, pager, next" :total="total" :page-size="size"
      :current-page="page" :page-sizes="[10, 20, 50]" @current-change="onPage" @size-change="onSizeChange" />

    <el-dialog v-model="createVisible" title="新建问卷" width="520px">
      <el-form label-width="52px">
        <el-form-item label="标题" required>
          <el-input v-model="createForm.title" :maxlength="SURVEY_TITLE_MAX" show-word-limit
            placeholder="必填，不超过 100 字（DM-08）" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="createForm.description" type="textarea" :rows="3" :maxlength="SURVEY_DESC_MAX"
            show-word-limit placeholder="选填，不超过 500 字" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="onCreate">创建草稿</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.title {
  margin: 0;
  font-size: 18px;
}

.sub {
  margin: 8px 0 12px;
  color: #909399;
  font-size: 13px;
}

.filters {
  margin-bottom: 4px;
}

.pager {
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
