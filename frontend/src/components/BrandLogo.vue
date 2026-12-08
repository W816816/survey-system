<script setup>
defineProps({
  size: { type: Number, default: 28 },
  label: { type: String, default: '在线问卷平台' },
  sub: { type: String, default: '' },
  compact: { type: Boolean, default: false },
})
</script>

<template>
  <span class="brand-lockup" :class="{ 'is-compact': compact }">
    <span class="brand-mark" :style="{ width: `${size}px`, height: `${size}px` }" aria-hidden="true">
      <svg viewBox="0 0 28 28" fill="none" xmlns="http://www.w3.org/2000/svg">
        <rect width="28" height="28" rx="8" fill="#0F172A" />
        <rect x="0.5" y="0.5" width="27" height="27" rx="7.5" stroke="white" stroke-opacity="0.14" />
        <path
          d="M8.5 14.2L12.1 17.8L19.8 10.1"
          stroke="#FFFFFF"
          stroke-width="2.3"
          stroke-linecap="round"
          stroke-linejoin="round"
        />
        <circle cx="20.5" cy="18.5" r="2.2" fill="#818CF8" />
      </svg>
    </span>
    <span v-if="!compact" class="brand-text">
      <span class="brand-name">{{ label }}</span>
      <span v-if="sub" class="brand-sub">{{ sub }}</span>
    </span>
  </span>
</template>

<style scoped>
.brand-lockup {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  user-select: none;
}

.brand-mark {
  display: inline-flex;
  flex-shrink: 0;
  border-radius: 8px;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.18);
  transition: transform 180ms var(--ease-spring);
}

.brand-lockup:hover .brand-mark {
  transform: scale(1.04);
}

.brand-mark svg {
  width: 100%;
  height: 100%;
  display: block;
}

.brand-text {
  display: inline-flex;
  flex-direction: column;
  line-height: 1.15;
}

.brand-name {
  font-size: 15px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.brand-sub {
  margin-top: 2px;
  font-size: 11px;
  font-weight: 500;
  color: var(--text-tertiary);
}
</style>
