<script setup>
// 我的答卷（FR-06、DM-07）：本步只出「外壳」——顶栏 + 空态 + 返回入口。
// §9 第 2 步产出清单里 MySheets.vue 是外壳，列表接口 GET /api/answers/mine 在第 4 步随提交链路落地，
// 单份回看 GET /api/answers/{sheetId} 是 V1.2 补的 M3（第 5 步）。此处不臆造接口。
import { useRouter } from 'vue-router'
import StepPending from '@/components/StepPending.vue'
import FrontBar from '@/components/FrontBar.vue'

const router = useRouter()
</script>

<template>
  <div class="front">
    <FrontBar back />
    <el-main class="body">
      <h2 class="title">我的答卷</h2>
      <StepPending step="第 4 步" detail="GET /api/answers/mine 按 submit_time 倒序列出本人答卷，每行「查看」跳 /result/:sheetId 只读回看（FR-06、BR-11、DM-07）。" />
      <el-button link type="primary" @click="router.push('/')">返回问卷列表</el-button>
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
</style>
