<script setup>
// 第 1 步只交付登录/注册（DM-01）。其余页面按 §9 分期在后续步骤实现，这里给出可路由的占位，
// 避免后续步骤改动路由表（改动路由必须同步后端转发白名单，§2.1）。
defineProps({
  step: { type: String, required: true },
  detail: { type: String, default: '' },
})
</script>

<template>
  <el-empty :description="`本页面属于 §9 ${step}，第 1 步未实现`">
    <p v-if="detail" class="detail">{{ detail }}</p>
    <el-button type="primary" @click="$router.push('/')">返回问卷列表</el-button>
  </el-empty>
</template>

<style scoped>
.detail {
  color: #909399;
  font-size: 13px;
  margin: 0 0 12px;
}
</style>
