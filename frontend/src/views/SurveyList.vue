<script setup>
// 前台首页。第 2 步接 GET /api/surveys（FR-02、DM-02）；第 1 步只验证登录态与导航可用。
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import StepPending from '@/components/StepPending.vue'
import { isAdmin, isLogged, logout, session } from '@/stores/session'

const router = useRouter()

async function onLogout() {
  try {
    await logout()
    ElMessage.success('已退出登录')
    await router.replace('/login')
  } catch (error) {
    ElMessage.error(error.message || '退出失败')
  }
}
</script>

<template>
  <div class="front">
    <el-header class="bar">
      <span class="brand">在线问卷平台</span>
      <template v-if="isLogged()">
        <el-button link @click="router.push('/my')">我的答卷</el-button>
        <el-button v-if="isAdmin()" link type="primary" @click="router.push('/admin')">管理端</el-button>
        <el-button v-else-if="session.canPublish" link type="primary" @click="router.push('/my-admin/surveys')">我的问卷</el-button>
        <el-button link @click="onLogout">退出（uid {{ session.uid }}）</el-button>
      </template>
      <el-button v-else type="primary" link @click="router.push('/login')">登录</el-button>
    </el-header>
    <el-main>
      <StepPending step="第 2 步（问卷浏览）" detail="此处将展示 status=1 且未删除的问卷列表并分页（FR-02、BR-03）。" />
    </el-main>
  </div>
</template>

<style scoped>
.bar {
  display: flex;
  align-items: center;
  gap: 16px;
  border-bottom: 1px solid #ebeef5;
  background: #fff;
}

.brand {
  margin-right: auto;
  font-weight: 600;
}
</style>
