<script setup>
// 管理端 / 创作台问卷列表：支持按状态、关键字筛选，新建、编辑、题目、统计、状态流转与删除
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'
import MorphBubbleModal from '@/components/MorphBubbleModal.vue'
import SlidingTabs from '@/components/SlidingTabs.vue'
import {
  closeSurvey,
  createSurvey,
  deleteSurvey,
  listSurveys,
  publishSurvey,
  reopenSurvey,
} from '@/api/admin'
import {
  SURVEY_CLOSED,
  SURVEY_DESC_MAX,
  SURVEY_DRAFT,
  SURVEY_PUBLISHED,
  SURVEY_STATUS_LABEL,
  SURVEY_TITLE_MAX,
} from '@/constants'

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
const createOrigin = ref(null)
const createForm = reactive({ title: '', description: '' })

const statusTabs = [
  { label: '全部', value: '' },
  { label: '草稿', value: SURVEY_DRAFT },
  { label: '已发布', value: SURVEY_PUBLISHED },
  { label: '已关闭', value: SURVEY_CLOSED },
]

function openCreate(event) {
  const el = event?.target?.closest?.('button, a, [role="button"]') || event?.currentTarget
  if (el && el.getBoundingClientRect) {
    const r = el.getBoundingClientRect()
    createOrigin.value = { left: r.left, top: r.top, width: r.width, height: r.height }
  } else {
    createOrigin.value = null
  }
  createVisible.value = true
}

const statusText = (status) => SURVEY_STATUS_LABEL[status] || '未知'
const statusPillClass = (status) => {
  if (status === SURVEY_PUBLISHED) return 'status-pill--success'
  if (status === SURVEY_CLOSED) return 'status-pill--warning'
  return 'status-pill--info'
}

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

function selectStatus(val) {
  filters.status = val
  search()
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
  if (!createForm.title.trim()) {
    ElMessage.warning('请输入问卷标题')
    return
  }
  creating.value = true
  try {
    const created = await createSurvey(scope.value, {
      title: createForm.title.trim(),
      description: createForm.description.trim(),
    })
    ElMessage.success('草稿已创建，接下来可以继续完善题目')
    createForm.title = ''
    createForm.description = ''
    createVisible.value = false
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

async function onPublish(row) {
  try {
    await publishSurvey(scope.value, row.id)
    ElMessage.success('问卷已发布上线')
  } catch (error) {
    ElMessage.error(error.message || '发布校验未通过，问卷仍为草稿')
  } finally {
    load()
  }
}

async function onClose(row) {
  try {
    await closeSurvey(scope.value, row.id)
    ElMessage.success('问卷已关闭，前台将不再接受新作答')
  } catch (error) {
    ElMessage.error(error.message || '关闭失败')
  } finally {
    load()
  }
}

async function onReopen(row) {
  try {
    await reopenSurvey(scope.value, row.id)
    ElMessage.success('问卷已重新开放')
  } catch (error) {
    ElMessage.error(error.message || '重新开放失败')
  } finally {
    load()
  }
}

async function onDelete(row) {
  const hasSheets = row.sheetCount > 0
  try {
    await ElMessageBox.confirm(
      hasSheets
        ? `「${row.title}」已收集 ${row.sheetCount} 份答卷。删除后问卷将不再对外展示，已有答卷历史仍会妥善保留，确认删除吗？`
        : `确认删除问卷「${row.title}」吗？`,
      '删除问卷',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' },
    )
  } catch (error) {
    return
  }
  try {
    await deleteSurvey(scope.value, row.id)
    ElMessage.success('问卷已删除')
    load()
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="survey-manage">
    <header class="section-header">
      <div>
        <h1 class="section-title">{{ isMy ? '我的问卷' : '问卷管理' }}</h1>
        <p class="section-subtitle">
          {{ isMy ? '管理由你创建的全部问卷，支持题目编排、发布与结果分析。' : '统一管理全平台问卷的生命周期、题目内容与数据统计。' }}
        </p>
      </div>
      <el-button type="primary" size="default" @click="openCreate($event)">
        <el-icon style="margin-right: 5px"><Plus /></el-icon>
        新建问卷
      </el-button>
    </header>

    <!-- 筛选工具栏 -->
    <section class="toolbar-card page-card">
      <SlidingTabs
        v-model="filters.status"
        :options="statusTabs"
        aria-label="按状态筛选"
        @change="selectStatus"
      />

      <div class="search-group">
        <el-input
          v-model="filters.keyword"
          placeholder="搜索问卷标题..."
          :prefix-icon="Search"
          clearable
          class="search-input"
          @keyup.enter="search"
          @clear="search"
        />
        <el-button @click="search">搜索</el-button>
      </div>
    </section>

    <!-- 表格卡片 -->
    <section class="table-card page-card">
      <el-table :data="rows" class="data-table">
        <el-table-column prop="id" label="ID" width="76">
          <template #default="{ row }">
            <span class="mono id-text">#{{ row.id }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="title" label="问卷标题" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <button type="button" class="title-link" @click="openEdit(row)">
              {{ row.title }}
            </button>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="108">
          <template #default="{ row }">
            <span class="status-pill" :class="statusPillClass(row.status)">
              <span class="dot" />
              {{ statusText(row.status) }}
            </span>
          </template>
        </el-table-column>

        <el-table-column v-if="!isMy" prop="creatorName" label="创建人" width="120" show-overflow-tooltip />

        <el-table-column label="题目" width="80" align="center">
          <template #default="{ row }">
            <span class="num metric-badge">{{ row.questionCount }}</span>
          </template>
        </el-table-column>

        <el-table-column label="答卷" width="80" align="center">
          <template #default="{ row }">
            <span class="num metric-badge">{{ row.sheetCount }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" min-width="290" align="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link type="primary" @click="openQuestions(row)">题目</el-button>
              <el-button link type="primary" @click="openStat(row)">统计</el-button>
              <span class="action-divider" />
              <el-button v-if="row.status === 0" link type="success" @click="onPublish(row)">发布</el-button>
              <el-button v-if="row.status === 1" link type="warning" @click="onClose(row)">关闭</el-button>
              <el-button v-if="row.status === 2" link type="success" @click="onReopen(row)">重新开放</el-button>
              <el-button link type="danger" @click="onDelete(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="table-footer">
        <el-pagination
          layout="total, sizes, prev, pager, next"
          :total="total"
          :page-size="size"
          :current-page="page"
          :page-sizes="[10, 20, 50]"
          @current-change="onPage"
          @size-change="onSizeChange"
        />
      </div>
    </section>

    <!-- 新建问卷：由按钮处以苹果气泡形式释放卡片 -->
    <MorphBubbleModal
      v-model="createVisible"
      title="新建问卷"
      subtitle="填写基础信息创建草稿，随后即可编排题目"
      width="520px"
      :origin-rect="createOrigin"
    >
      <el-form label-position="top">
        <el-form-item label="问卷标题" required>
          <el-input
            v-model="createForm.title"
            :maxlength="SURVEY_TITLE_MAX"
            show-word-limit
            placeholder="例如：2026 年度产品体验满意度调研"
          />
        </el-form-item>
        <el-form-item label="问卷简介（选填）">
          <el-input
            v-model="createForm.description"
            type="textarea"
            :rows="4"
            :maxlength="SURVEY_DESC_MAX"
            show-word-limit
            placeholder="简要介绍本次调研的目的、预计用时或填写须知"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="onCreate">创建草稿并编辑</el-button>
      </template>
    </MorphBubbleModal>
  </div>
</template>

<style scoped>
.toolbar-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  padding: 12px 16px;
  margin-bottom: 16px;
}

.search-group {
  display: flex;
  align-items: center;
  gap: 8px;
}

.search-input {
  width: 240px;
}

.table-card {
  overflow: hidden;
}

.id-text {
  font-size: 12.5px;
  color: var(--text-tertiary);
}

.title-link {
  appearance: none;
  border: none;
  background: transparent;
  padding: 0;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-primary);
  cursor: pointer;
  text-align: left;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  display: block;
}

.title-link:hover {
  color: var(--accent);
}

.metric-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 28px;
  height: 22px;
  padding: 0 8px;
  border-radius: var(--radius-pill);
  background: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 12.5px;
  font-weight: 600;
}

.row-actions {
  display: inline-flex;
  align-items: center;
  justify-content: flex-end;
  gap: 2px;
  flex-wrap: wrap;
}

.action-divider {
  width: 1px;
  height: 12px;
  background: var(--border-default);
  margin: 0 6px;
}

.table-footer {
  display: flex;
  justify-content: flex-end;
  padding: 14px 18px;
  border-top: 1px solid var(--border-subtle);
  background: #fafafa;
}

@media (max-width: 640px) {
  .search-group {
    width: 100%;
  }
  .search-input {
    flex: 1;
    width: auto;
  }
}
</style>
