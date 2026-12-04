<script setup>
// 前台问卷列表（FR-02、DM-02 / BR-03）：只呈现已发布且未删除的问卷，分页；
// 本人已提交过的标「已完成」，点它直接进结果页回看（FR-06、BR-11）。
// 游客同样可浏览（§8.2a）：接口不带 Cookie 也返回 200，此时 submitted 恒 false。
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listSurveys } from '@/api/survey'
import FrontBar from '@/components/FrontBar.vue'

const router = useRouter()
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)

async function load() {
  loading.value = true
  try {
    const data = await listSurveys(page.value, size.value)
    rows.value = data.list || []
    total.value = Number(data.total || 0)
  } catch (error) {
    ElMessage.error(error.message || '加载问卷列表失败')
  } finally {
    loading.value = false
  }
}

function onPage(next) {
  page.value = next
  load()
}

function open(row) {
  // 已提交 → 结果页只读回看；未提交 → 答题页（DM-02、DM-03）
  if (row.submitted && row.sheetId) {
    router.push(`/result/${row.sheetId}`)
    return
  }
  router.push(`/answer/${row.id}`)
}

onMounted(load)
</script>

<template>
  <div class="front">
    <FrontBar />
    <el-main v-loading="loading" class="list">
      <h2 class="title">问卷列表</h2>
      <p class="sub">仅显示已发布的问卷（BR-03）。游客可浏览，作答需登录（FR-02、BR-05）。</p>
      <el-empty v-if="!loading && rows.length === 0" description="暂无已发布的问卷" />
      <el-card v-for="row in rows" :key="row.id" class="item" shadow="hover">
        <div class="row">
          <div class="meta">
            <div class="name">
              {{ row.title }}
              <el-tag v-if="row.submitted" type="success" size="small" effect="plain">已完成</el-tag>
            </div>
            <div class="desc">{{ row.description || '（无描述）' }}</div>
            <div class="count">共 {{ row.questionCount }} 题</div>
          </div>
          <el-button type="primary" @click="open(row)">
            {{ row.submitted ? '查看结果' : '开始填写' }}
          </el-button>
        </div>
      </el-card>
      <el-pagination
        v-if="total > size"
        class="pager"
        layout="total, prev, pager, next"
        :total="total"
        :page-size="size"
        :current-page="page"
        @current-change="onPage"
      />
    </el-main>
  </div>
</template>

<style scoped>
.list {
  max-width: 860px;
  margin: 0 auto;
  width: 100%;
}

.title {
  margin: 8px 0 4px;
  font-size: 20px;
}

.sub {
  margin: 0 0 16px;
  color: #909399;
  font-size: 13px;
}

.item {
  margin-bottom: 12px;
}

.row {
  display: flex;
  align-items: center;
  gap: 16px;
}

.meta {
  flex: 1;
  min-width: 0;
}

.name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.desc {
  margin-top: 4px;
  color: #606266;
  font-size: 13px;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.count {
  margin-top: 6px;
  color: #909399;
  font-size: 12px;
}

.pager {
  justify-content: center;
  margin: 16px 0 24px;
}
</style>
