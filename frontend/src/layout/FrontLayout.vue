<script setup>
// 前台持久化布局外壳：固定顶部导航栏，切换「问卷广场 / 我的答卷」等子页时仅过渡下方内容区，零抖动
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import FrontBar from '@/components/FrontBar.vue'

const route = useRoute()
const showBack = computed(() => Boolean(route.meta?.showBack))
</script>

<template>
  <div class="front-shell">
    <FrontBar :back="showBack" />

    <div class="front-stage">
      <RouterView v-slot="{ Component, route: childRoute }">
        <Transition name="front-view-fade" mode="out-in">
          <component :is="Component" :key="childRoute.path" />
        </Transition>
      </RouterView>
    </div>
  </div>
</template>

<style scoped>
.front-stage {
  position: relative;
  min-height: calc(100vh - var(--topbar-height));
}
</style>
