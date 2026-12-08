<script setup>
// 苹果 Segmented Control 风格滑动选中框：切换选项时胶囊带微弹性滑移并自适应宽度
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps({
  modelValue: { type: [String, Number], required: true },
  options: { type: Array, required: true }, // [{ label, value }]
  ariaLabel: { type: String, default: '切换选项' },
  size: { type: String, default: 'default' }, // 'default' | 'sm'
})

const emit = defineEmits(['update:modelValue', 'change'])

const trackRef = ref(null)
const btnRefs = ref([])
const pill = ref({ left: 0, width: 0, ready: false, animated: false })
let resizeObs = null

function measure(animate = true) {
  nextTick(() => {
    const idx = props.options.findIndex((o) => o.value === props.modelValue)
    const el = btnRefs.value[idx]
    if (!el) return
    pill.value = {
      left: el.offsetLeft,
      width: el.offsetWidth,
      ready: true,
      animated: animate && pill.value.ready,
    }
  })
}

function select(val) {
  if (val === props.modelValue) return
  emit('update:modelValue', val)
  emit('change', val)
}

watch(() => props.modelValue, () => measure(true))
watch(() => props.options, () => measure(false), { deep: true })

onMounted(() => {
  measure(false)
  if (typeof ResizeObserver !== 'undefined' && trackRef.value) {
    resizeObs = new ResizeObserver(() => measure(false))
    resizeObs.observe(trackRef.value)
  }
})

onBeforeUnmount(() => {
  resizeObs?.disconnect()
})
</script>

<template>
  <div
    ref="trackRef"
    class="sliding-tabs"
    :class="`sliding-tabs--${size}`"
    role="tablist"
    :aria-label="ariaLabel"
  >
    <span
      v-if="pill.ready"
      class="sliding-tabs__thumb"
      :class="{ 'is-animated': pill.animated }"
      aria-hidden="true"
      :style="{
        width: `${pill.width}px`,
        transform: `translate3d(${pill.left}px, 0, 0)`,
      }"
    />

    <button
      v-for="(opt, idx) in options"
      :key="String(opt.value)"
      :ref="(el) => { if (el) btnRefs[idx] = el }"
      type="button"
      role="tab"
      :aria-selected="modelValue === opt.value"
      class="sliding-tabs__btn"
      :class="{ 'is-active': modelValue === opt.value }"
      @click="select(opt.value)"
    >
      {{ opt.label }}
    </button>
  </div>
</template>

<style scoped>
.sliding-tabs {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 3px;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.055);
  box-shadow: inset 0 1px 2px rgba(15, 23, 42, 0.06);
  user-select: none;
}

.sliding-tabs__thumb {
  position: absolute;
  top: 3px;
  bottom: 3px;
  left: 0;
  border-radius: 7.5px;
  background: #ffffff;
  border: 1px solid rgba(15, 23, 42, 0.06);
  box-shadow:
    0 2px 8px -1px rgba(15, 23, 42, 0.1),
    0 1px 2px rgba(15, 23, 42, 0.06);
  pointer-events: none;
  z-index: 0;
  will-change: transform, width;
}

.sliding-tabs__thumb.is-animated {
  transition:
    transform 380ms cubic-bezier(0.32, 1.32, 0.56, 1),
    width 360ms cubic-bezier(0.32, 1.24, 0.56, 1);
}

.sliding-tabs__btn {
  position: relative;
  z-index: 1;
  appearance: none;
  border: none;
  background: transparent;
  height: 30px;
  padding: 0 13px;
  border-radius: 7px;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary);
  cursor: pointer;
  white-space: nowrap;
  transition: color 180ms var(--ease-out), transform 120ms var(--ease-out);
}

.sliding-tabs--sm .sliding-tabs__btn {
  height: 28px;
  padding: 0 11px;
  font-size: 12.5px;
}

.sliding-tabs__btn:hover:not(.is-active) {
  color: var(--text-primary);
}

.sliding-tabs__btn:active {
  transform: scale(0.96);
}

.sliding-tabs__btn.is-active {
  color: var(--text-primary);
  font-weight: 620;
}
</style>
