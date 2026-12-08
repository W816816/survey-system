<script setup>
// 答卷管理列表：按问卷与提交日期筛选分页，支持一键导出当前问卷的 CSV 数据
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Download, Search } from '@element-plus/icons-vue'
import { exportCsvUrl, listSheets, listSurveys } from '@/api/admin'

const route = useRoute()
const router = useRouter()

const scope = computed(() => (route.path.startsWith('/my-admin') ? 'my' : 'admin'))

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const filters = reactive({ surveyId: '', from: '', to: '' })
const surveys = ref([])

// 自适应表格最大高度，确保长列表表头吸顶并启用表格内部纵向滚动条
const tableMaxHeight = ref(480)
function updateTableMaxHeight() {
  tableMaxHeight.value = Math.max(340, window.innerHeight - 340)
}

function durationText(seconds) {
  if (seconds == null) return '—'
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  return minutes > 0 ? `${minutes} 分 ${rest} 秒` : `${rest} 秒`
}

function initials(name) {
  const s = String(name || '?').trim()
  return s ? s.slice(0, 1).toUpperCase() : '?'
}

async function loadSurveys() {
  try {
    const data = await listSurveys(scope.value, { page: 1, size: 100 })
    surveys.value = data.list || []
  } catch (error) {
    ElMessage.error(error.message || '加载问卷列表失败')
  }
}

async function load() {
  if (scope.value === 'my' && !filters.surveyId) {
    rows.value = []
    total.value = 0
    return
  }
  loading.value = true
  try {
    const data = await listSheets(scope.value, {
      surveyId: filters.surveyId,
      from: filters.from,
      to: filters.to,
      page: page.value,
      size: size.value,
    })
    rows.value = data.list || []
    total.value = Number(data.total || 0)
  } catch (error) {
    ElMessage.error(error.message || '加载答卷列表失败')
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function exportCsv() {
  if (!filters.surveyId) {
    ElMessage.warning('请先选择要导出的问卷')
    return
  }
  window.location.href = exportCsvUrl(scope.value, filters.surveyId)
}

onMounted(async () => {
  updateTableMaxHeight()
  window.addEventListener('resize', updateTableMaxHeight, { passive: true })
  await loadSurveys()
  const fromQuery = route.query.surveyId
  if (fromQuery) {
    filters.surveyId = String(fromQuery)
  }
  await load()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', updateTableMaxHeight)
})
</script>

<template>
  <div class="sheets-page">
    <header class="section-header">
      <div>
        <h1 class="section-title">答卷管理</h1>
        <p class="section-subtitle">检索已回收的答卷记录，支持按问卷一键导出完整 CSV 数据</p>
      </div>
      <el-tooltip
        :disabled="Boolean(filters.surveyId)"
        content="请先在下方选择一份问卷后再导出"
        placement="bottom"
      >
        <span>
          <el-button type="primary" :disabled="!filters.surveyId" @click="exportCsv">
            <el-icon style="margin-right: 5px"><Download /></el-icon>
            导出 CSV
          </el-button>
        </span>
      </el-tooltip>
    </header>

    <!-- 筛选工具栏 -->
    <section class="toolbar-card page-card">
      <div class="filter-row">
        <div class="filter-item">
          <span class="filter-label">所属问卷</span>
          <el-select
            v-model="filters.surveyId"
            placeholder="请选择问卷"
            clearable
            filterable
            style="width: 260px"
            @change="search"
          >
            <el-option v-for="item in surveys" :key="item.id" :label="item.title" :value="String(item.id)" />
          </el-select>
        </div>

        <div class="filter-item">
          <span class="filter-label">提交日期</span>
          <div class="date-range">
            <el-date-picker
              v-model="filters.from"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="起始日期"
              style="width: 146px"
            />
            <span class="dash">至</span>
            <el-date-picker
              v-model="filters.to"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="截止日期"
              style="width: 146px"
            />
          </div>
        </div>

        <el-button @click="search">
          <el-icon style="margin-right: 4px"><Search /></el-icon>
          查询
        </el-button>
      </div>
    </section>

    <div v-if="scope === 'my' && !filters.surveyId" class="empty-card page-card">
      <el-empty description="请在上方选择一份你创建的问卷以查看答卷记录" />
    </div>

    <section v-else class="table-card page-card">
      <el-table
        v-loading="loading"
        :data="rows"
        :max-height="tableMaxHeight"
        scrollbar-always-on
        class="table admin-data-table"
      >
        <el-table-column prop="sheetId" label="答卷编号" min-width="118" align="center" header-align="center">
          <template #default="{ row }">
            <span class="mono id-text">#{{ row.sheetId }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="surveyTitle" label="所属问卷" min-width="240" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="survey-name">{{ row.surveyTitle }}</span>
          </template>
        </el-table-column>

        <el-table-column label="提交人" min-width="168" align="center" header-align="center" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="submitter">
              <span class="submitter-avatar">{{ initials(row.submitterName) }}</span>
              <span class="submitter-name">{{ row.submitterName }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="提交时间" min-width="196" align="center" header-align="center">
          <template #default="{ row }">
            <span class="mono time-text">{{ row.submitTime }}</span>
          </template>
        </el-table-column>

        <el-table-column label="作答耗时" min-width="132" align="center" header-align="center">
          <template #default="{ row }">
            <span class="duration-chip num">{{ durationText(row.durationSec) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="128" align="center" header-align="center">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button
                link
                type="primary"
                class="action-link"
                @click="router.push(`/${scope === 'my' ? 'my-admin' : 'admin'}/sheets/${row.sheetId}`)"
              >
                查看详情
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="table-footer">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="search"
        />
      </div>
    </section>
  </div>
</template>

<style scoped>
.toolbar-card {
  padding: 14px 18px;
  margin-bottom: 16px;
}

.filter-row {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
}

.filter-item {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary);
  white-space: nowrap;
}

.date-range {
  display: flex;
  align-items: center;
  gap: 8px;
}

.dash {
  font-size: 12.5px;
  color: var(--text-muted);
}

.empty-card {
  padding: 48px 20px;
}

.table-card {
  overflow: hidden;
}

.id-text {
  font-size: 12.5px;
  color: var(--text-tertiary);
}

.survey-name {
  font-weight: 550;
  color: var(--text-primary);
}

.submitter {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  max-width: 100%;
}

.submitter-avatar {
  width: 24px;
  height: 24px;
  border-radius: 7px;
  background: var(--accent-soft);
  color: var(--accent-text);
  font-size: 11.5px;
  font-weight: 650;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.submitter-name {
  font-size: 13.5px;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.time-text {
  font-size: 12.5px;
  color: var(--text-secondary);
  white-space: nowrap;
}

.duration-chip {
  display: inline-block;
  padding: 2px 10px;
  border-radius: var(--radius-pill);
  background: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 550;
  white-space: nowrap;
}

.table-actions {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  white-space: nowrap;
}

.action-link {
  padding: 4px 6px;
  margin: 0 !important;
  white-space: nowrap;
}

.table-footer {
  display: flex;
  justify-content: flex-end;
  padding: 14px 18px;
  border-top: 1px solid var(--border-subtle);
  background: #fafafa;
}
</style>
