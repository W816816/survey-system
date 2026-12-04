<script setup>
// FR-18：403 / 404 统一入口（§2.3）
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()
const code = computed(() => Number(route.meta.code) || 404)
</script>

<template>
  <div class="error-page">
    <el-result :icon="code === 403 ? 'warning' : 'info'" :title="String(code)" :sub-title="code === 403 ? '没有访问权限（BR-13）' : '页面不存在'">
      <template #extra>
        <el-button type="primary" @click="$router.push('/')">回到首页</el-button>
        <el-button v-if="code === 403" @click="$router.push('/login')">去登录</el-button>
      </template>
    </el-result>
  </div>
</template>

<style scoped>
.error-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 80vh;
}
</style>
