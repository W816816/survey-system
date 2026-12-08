<script setup>
// 403 / 404 统一错误页
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { HomeFilled, Lock } from '@element-plus/icons-vue'

const route = useRoute()
const code = computed(() => Number(route.meta.code) || 404)
</script>

<template>
  <div class="error-shell front-shell">
    <div class="error-card animate-in">
      <div class="error-code mono">{{ code }}</div>
      <h1 class="error-title">{{ code === 403 ? '暂无访问权限' : '页面未找到' }}</h1>
      <p class="error-desc">
        {{
          code === 403
            ? '你当前登录的账号暂未获得访问该区域的权限，请切换拥有权限的账号或返回首页。'
            : '你访问的页面可能已移动、关闭或不存在，请检查链接地址。'
        }}
      </p>
      <div class="error-actions">
        <el-button type="primary" size="large" @click="$router.push('/')">
          <el-icon style="margin-right: 6px"><HomeFilled /></el-icon>
          返回问卷广场
        </el-button>
        <el-button v-if="code === 403" size="large" @click="$router.push('/login')">
          <el-icon style="margin-right: 6px"><Lock /></el-icon>
          切换账号登录
        </el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.error-shell {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
}

.error-card {
  width: 100%;
  max-width: 460px;
  text-align: center;
  padding: 44px 36px 38px;
  border-radius: var(--radius-xl);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-md);
}

.error-code {
  font-size: 68px;
  font-weight: 750;
  line-height: 1;
  letter-spacing: -0.04em;
  background: linear-gradient(135deg, #0f172a 0%, #4f46e5 100%);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
  margin-bottom: 14px;
}

.error-title {
  margin: 0;
  font-size: 22px;
  font-weight: 650;
  color: var(--text-primary);
}

.error-desc {
  margin: 10px 0 26px;
  font-size: 14px;
  line-height: 1.65;
  color: var(--text-tertiary);
}

.error-actions {
  display: flex;
  justify-content: center;
  gap: 10px;
  flex-wrap: wrap;
}
</style>
