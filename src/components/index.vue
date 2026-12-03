<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

const router = useRouter()
const route = useRoute()

// 侧边栏折叠状态：false 展开（200px），true 折叠（64px）
const isCollapse = ref(false)

const asideWidth = computed(() => (isCollapse.value ? '64px' : '200px'))

// 当前菜单高亮项与路由保持一致
const activeMenu = computed(() => route.path)

const handleSelect = (index) => {
  if (index !== route.path) {
    router.push(index)
  }
}

// 退出系统
const logout = () => {
  ElMessageBox.confirm('确定要退出当前账号吗？', '提示', {
    confirmButtonText: '确定退出',
    cancelButtonText: '取消',
    type: 'warning',
  })
    .then(() => {
      localStorage.removeItem('token')
      ElMessage.success('已退出系统')
      router.replace('/index')
    })
    .catch(() => {})
}

const handleCommand = (command) => {
  if (command === 'logout') {
    logout()
  }
}
</script>

<template>
  <el-container class="home-container">
    <el-header class="home-header">
      <span class="home-logo">网上衣橱后台管理</span>

      <el-dropdown class="home-user" @command="handleCommand">
        <span class="el-dropdown-link">
          退出登录
          <el-icon class="el-icon--right">
            <ArrowDown />
          </el-icon>
        </span>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="logout">退出系统</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </el-header>

    <el-container class="home-body">
      <el-aside :width="asideWidth" class="home-aside">
        <div class="expfold">
          <el-icon class="expfold-icon">
            <Expand v-if="isCollapse === false" @click="isCollapse = true" />
            <Fold v-else @click="isCollapse = false" />
          </el-icon>
        </div>

        <el-menu
          :default-active="activeMenu"
          :collapse="isCollapse"
          :collapse-transition="false"
          class="home-menu"
          @select="handleSelect"
        >
          <el-menu-item index="/home">
            <el-icon><Setting /></el-icon>
            <template #title>首页</template>
          </el-menu-item>
          <el-menu-item index="/clothtype">
            <el-icon><UserFilled /></el-icon>
            <template #title>衣服类型管理</template>
          </el-menu-item>
          <el-menu-item index="/order">
            <el-icon><StarFilled /></el-icon>
            <template #title>订单管理</template>
          </el-menu-item>
          <el-menu-item index="/user">
            <el-icon><User /></el-icon>
            <template #title>用户管理</template>
          </el-menu-item>
        </el-menu>
      </el-aside>

      <el-container class="home-content">
        <el-main class="home-main">
          <RouterView />
        </el-main>
        <el-footer class="home-footer">网上衣橱后台管理系统 ©2026</el-footer>
      </el-container>
    </el-container>
  </el-container>
</template>

<style scoped>
</style>
