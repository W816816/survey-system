<script setup>
// 前台顶栏（方案 §2.3 公共部分）：游客只看「登录」，登录后按 role / canPublish 出不同入口（§4.1）。
// 入口只是导航，真实权限由后端 401/403 判定（§1.3）。
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { isAdmin, isLogged, loadMe, logout, session } from '@/stores/session'

const router = useRouter()
const props = defineProps({
  // 非首页时给出「返回列表」的去处（FR-02 → FR-03 的来回跳转）
  back: { type: Boolean, default: false },
})

onMounted(() => {
  if (!session.loaded) {
    loadMe().catch(() => {})
  }
})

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
  <el-header class="bar">
    <span class="brand" @click="router.push('/')">在线问卷平台</span>
    <el-button v-if="props.back" link @click="router.push('/')">问卷列表</el-button>
    <template v-if="isLogged()">
      <el-button link @click="router.push('/my')">我的答卷</el-button>
      <el-button v-if="isAdmin()" link type="primary" @click="router.push('/admin')">管理端</el-button>
      <el-button v-else-if="session.canPublish" link type="primary" @click="router.push('/my-admin/surveys')">我的问卷</el-button>
      <el-button link @click="onLogout">退出（uid {{ session.uid }}）</el-button>
    </template>
    <el-button v-else type="primary" link @click="router.push('/login')">登录</el-button>
  </el-header>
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
  cursor: pointer;
}
</style>
