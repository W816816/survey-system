<script setup>
// 管理端首页（第 3 步）：只给问卷规模概览与入口。
// 答卷/统计口径在第 5、6 步实现，这里不放未实现的指标。
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listSurveys } from '@/api/admin'
import { SURVEY_CLOSED, SURVEY_DRAFT, SURVEY_PUBLISHED } from '@/constants'

const router = useRouter()
const loading = ref(false)
const cards = ref([
  { key: 'all', label: '问卷总数', value: 0 },
  { key: 'draft', label: '草稿', value: 0 },
  { key: 'published', label: '已发布', value: 0 },
  { key: 'closed', label: '已关闭', value: 0 },
])
const recent = ref([])

const count = async (status) => Number((await listSurveys('admin', { status, page: 1, size: 1 })).total || 0)

async function load() {
  loading.value = true
  try {
    const [all, draft, published, closed, page] = await Promise.all([
      count(null),
      count(SURVEY_DRAFT),
      count(SURVEY_PUBLISHED),
      count(SURVEY_CLOSED),
      listSurveys('admin', { page: 1, size: 5 }),
    ])
    cards.value = [
      { key: 'all', label: '问卷总数', value: all },
      { key: 'draft', label: '草稿', value: draft },
      { key: 'published', label: '已发布', value: published },
      { key: 'closed', label: '已关闭', value: closed },
    ]
    recent.value = page.list || []
  } catch (error) {
    ElMessage.error(error.message || '加载概览失败')
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <h2 class="title">管理端首页</h2>
    <div class="cards">
      <el-card v-for="card in cards" :key="card.key" class="card" shadow="never">
        <div class="num">{{ card.value }}</div>
        <div class="label">{{ card.label }}</div>
      </el-card>
    </div>

    <h3 class="section">最近问卷</h3>
    <el-empty v-if="recent.length === 0" description="还没有问卷" />
    <el-table v-else :data="recent" border size="small">
      <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
      <el-table-column prop="statusName" label="状态" width="90" />
      <el-table-column prop="questionCount" label="题目" width="70" align="center" />
      <el-table-column prop="sheetCount" label="答卷" width="70" align="center" />
      <el-table-column label="" width="90">
        <template #default="{ row }">
          <el-button link type="primary" @click="router.push(`/admin/surveys/${row.id}`)">管理</el-button>
        </template>
      </el-table-column>
    </el-table>

    <p class="note">答卷查看、导出与统计在第 5、6 步交付；用户管理在第 7 步。</p>
  </div>
</template>

<style scoped>
.title {
  margin: 0 0 12px;
  font-size: 18px;
}

.cards {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.card {
  min-width: 140px;
}

.num {
  font-size: 26px;
  font-weight: 600;
}

.label {
  color: #909399;
  font-size: 13px;
}

.section {
  margin: 20px 0 8px;
  font-size: 15px;
}

.note {
  margin-top: 12px;
  color: #909399;
  font-size: 12px;
}
</style>
