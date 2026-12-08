<script setup>
// 统一轻量 Shimmer 骨架占位块，保持与真实卡片等几何尺寸以消除布局跳动（CLS）
defineProps({
  width: { type: String, default: '100%' },
  height: { type: String, default: '16px' },
  radius: { type: String, default: '8px' },
})
</script>

<template>
  <span
    class="sk-block"
    aria-hidden="true"
    :style="{ width, height, borderRadius: radius }"
  />
</template>

<style scoped>
.sk-block {
  display: block;
  position: relative;
  overflow: hidden;
  background: var(--bg-subtle);
}

.sk-block::after {
  content: '';
  position: absolute;
  inset: 0;
  transform: translateX(-100%);
  background: linear-gradient(
    90deg,
    transparent 0%,
    rgba(255, 255, 255, 0.72) 50%,
    transparent 100%
  );
  animation: skShimmer 1.35s var(--ease-in-out) infinite;
}

@keyframes skShimmer {
  100% {
    transform: translateX(100%);
  }
}

[data-motion='reduced'] .sk-block::after {
  display: none;
}
</style>
