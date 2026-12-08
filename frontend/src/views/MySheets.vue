<script setup>
// 我的答卷（FR-06、DM-07）：GET /api/answers/mine，按 submit_time 倒序，每行「查看」跳 /result/:sheetId。
// 只读列表：无编辑/删除入口（BR-11）。登录才能看，未登录由路由守卫跳 /login。
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listMySheets } from '@/api/survey'
import FrontBar from '@/components/FrontBar.vue'

const router = useRouter()
const loading = ref(false)
const sheets = ref([])

/** §4.8：耗时秒数转「X 分 Y 秒」；NULL 显示「未记录」。 */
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
    sheets.value = await listMySheets()
  } catch (error) {
    ElMessage.error(error.message || '加载我的答卷失败')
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
      <h2 class="title">我的答卷</h2>
      <el-empty v-if="!loading && sheets.length === 0" description="暂无答卷">
        <el-button type="primary" @click="router.push('/')">去填写问卷</el-button>
      </el-empty>
      <el-table v-else :data="sheets" class="table">
        <el-table-column prop="surveyTitle" label="问卷" />
        <el-table-column prop="submitTime" label="提交时间" width="180" />
        <el-table-column label="用时" width="120">
          <template #default="{ row }">{{ durationText(row.durationSec) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="primary" @click="router.push(`/result/${row.sheetId}`)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>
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
  margin: 8px 0 16px;
  font-size: 20px;
}

.table {
  width: 100%;
}
</style>
