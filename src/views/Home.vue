<script setup>
import { useRouter } from 'vue-router'

const router = useRouter()

const modules = [
  { title: '衣服类型管理', desc: '维护衣服分类、尺码与季节标签', path: '/clothtype', icon: 'UserFilled' },
  { title: '订单管理', desc: '查询订单状态、处理发货与退款', path: '/order', icon: 'StarFilled' },
  { title: '用户管理', desc: '查看会员信息、维护收货地址', path: '/user', icon: 'User' },
]

const go = (path) => router.push(path)
</script>

<template>
  <div class="page">
    <el-card shadow="never" class="welcome-card">
      <h2 class="welcome-title">欢迎进入网上衣橱后台管理系统</h2>
      <p class="welcome-desc">
        左侧菜单可切换功能模块，右上角可展开折叠侧边栏或退出登录。
      </p>
    </el-card>

    <el-row :gutter="16" class="module-row">
      <el-col v-for="item in modules" :key="item.path" :xs="24" :sm="12" :lg="8">
        <el-card shadow="hover" class="module-card" @click="go(item.path)">
          <div class="module-head">
            <el-icon :size="22" class="module-icon">
              <component :is="item.icon" />
            </el-icon>
            <span class="module-title">{{ item.title }}</span>
          </div>
          <p class="module-desc">{{ item.desc }}</p>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.welcome-title {
  margin: 0 0 8px;
  font-size: 20px;
  color: #303133;
}

.welcome-desc {
  margin: 0;
  font-size: 14px;
  color: #909399;
}

.module-card {
  cursor: pointer;
}

.module-head {
  display: flex;
  align-items: center;
  gap: 8px;
}

.module-icon {
  color: #409eff;
}

.module-title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.module-desc {
  margin: 10px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: #909399;
}
</style>
