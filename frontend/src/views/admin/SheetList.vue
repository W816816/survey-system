<script setup>
// 管理端答卷列表（FR-13、FR-15；DM-13、DM-14）：按问卷与提交日期筛选分页，带提交人与耗时。
// 导出走浏览器直连（后端已给 RFC 5987 中文文件名）；/my-admin 入口下只能看自己的问卷。
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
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

/** §4.8：耗时秒数转「1分36秒」；NULL 显示「—」。 */
function durationText(seconds) {
  if (seconds == null) {
    return '—'
  }
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  return minutes > 0 ? `${minutes}分${rest}秒` : `${rest}秒`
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

/** 导出当前筛选问卷的全部答卷（日期筛选不含，方案 §4.7 只按问卷导出）。 */
function exportCsv() {
  if (!filters.surveyId) {
    ElMessage.warning('请先选择问卷再导出')
    return
  }
  window.location.href = exportCsvUrl(scope.value, filters.surveyId)
}

onMounted(async () => {
  await loadSurveys()
  const fromQuery = route.query.surveyId
  if (fromQuery) {
    filters.surveyId = String(fromQuery)
  }
  await load()
})
</script>

<template>
  <div class="page">
    <div class="head">
      <h2 class="title">答卷管理</h2>
      <el-button type="primary" :disabled="!filters.surveyId" @click="exportCsv">导出 CSV</el-button>
    </div>
    <el-form inline class="filters">
      <el-form-item label="问卷">
        <el-select v-model="filters.surveyId" placeholder="选择问卷" clearable style="width: 260px" @change="search">
          <el-option v-for="item in surveys" :key="item.id" :label="item.title" :value="String(item.id)" />
        </el-select>
      </el-form-item>
      <el-form-item label="提交日期">
        <el-date-picker
          v-model="filters.from"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="起始日"
          style="width: 150px"
        />
        <span class="dash">~</span>
        <el-date-picker
          v-model="filters.to"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="截止日"
          style="width: 150px"
        />
      </el-form-item>
      <el-form-item>
        <el-button @click="search">查询</el-button>
      </el-form-item>
    </el-form>
    <el-empty v-if="scope === 'my' && !filters.surveyId" description="请先选择问卷（我的问卷入口只能按卷查看）" />
    <template v-else>
      <el-table v-loading="loading" :data="rows" class="table">
        <el-table-column prop="sheetId" label="答卷ID" width="100" />
        <el-table-column prop="surveyTitle" label="问卷" />
        <el-table-column prop="submitterName" label="提交人" width="140" />
        <el-table-column prop="submitTime" label="提交时间" width="180" />
        <el-table-column label="耗时" width="110">
          <template #default="{ row }">{{ durationText(row.durationSec) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              @click="router.push(`/${scope === 'my' ? 'my-admin' : 'admin'}/sheets/${row.sheetId}`)"
            >查看</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        class="pager"
        @current-change="load"
        @size-change="search"
      />
    </template>
  </div>
</template>

<style scoped>
.page {
  padding: 8px;
}

.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.title {
  margin: 0 0 12px;
  font-size: 20px;
}

.filters {
  margin-bottom: 8px;
}

.dash {
  margin: 0 8px;
  color: #909399;
}

.table {
  width: 100%;
}

.pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
