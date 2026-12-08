<script setup>
// 苹果风格「柔缓浮现」卡片弹窗组件（轻柔方向引导 + 无过冲阻尼浮升 + 毛玻璃同步景深）
// 打开时从景深中缓缓上浮凝结，无撞击感与回弹；关闭时轻盈下沉淡出。
import { nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { Close } from '@element-plus/icons-vue'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  width: { type: String, default: '500px' },
  // 触发源 DOMRect（{ left, top, width, height }），用于提供含蓄的按钮方向引导与微光涟漪
  originRect: { type: Object, default: null },
  closeOnBackdrop: { type: Boolean, default: true },
  destroyOnClose: { type: Boolean, default: false },
})

const emit = defineEmits(['update:modelValue', 'opened', 'closed'])

const mounted = ref(false)
const backdropActive = ref(false)
const contentVisible = ref(false)
const cardRef = ref(null)
const burstRef = ref(null)
let activeAnim = null
let burstAnim = null

function isMotionDisabled() {
  return typeof document !== 'undefined' && document.documentElement?.dataset?.motion === 'reduced'
}

function clamp(value, min, max) {
  return Math.min(max, Math.max(min, value))
}

function stopAnimation() {
  if (activeAnim) {
    try {
      activeAnim.cancel()
    } catch {
      // 忽略已结束动画取消异常
    }
    activeAnim = null
  }
  if (burstAnim) {
    try {
      burstAnim.cancel()
    } catch {
      // 忽略
    }
    burstAnim = null
  }
}

// 计算克制的浮现起点：仅保留极微弱的触发方向暗示，以轻柔垂直上浮为主，杜绝跨屏高速撞击
function computeFloatOffset(cardEl) {
  const cardRect = cardEl.getBoundingClientRect()
  const origin = props.originRect
  if (!origin || !cardRect.width || !cardRect.height) {
    return { fx: 0, fy: 22 }
  }
  const btnCx = origin.left + origin.width / 2
  const btnCy = origin.top + origin.height / 2
  const cardCx = cardRect.left + cardRect.width / 2
  const cardCy = cardRect.top + cardRect.height / 2
  const fx = clamp((btnCx - cardCx) * 0.055, -18, 18)
  const fy = 22 + clamp((btnCy - cardCy) * 0.035, -6, 8)
  return { fx, fy }
}

async function runOpen() {
  stopAnimation()
  mounted.value = true
  contentVisible.value = false
  backdropActive.value = false
  document.body.style.overflow = 'hidden'

  await nextTick()
  const cardEl = cardRef.value
  if (!cardEl) return

  // 下一帧同步启动遮罩毛玻璃渐入与卡片内容柔焦显影
  requestAnimationFrame(() => {
    if (!props.modelValue) return
    backdropActive.value = true
    contentVisible.value = true
  })

  if (isMotionDisabled()) {
    contentVisible.value = true
    emit('opened')
    return
  }

  // 在触发按钮处释放一圈柔和克制的微光涟漪
  const origin = props.originRect
  if (origin && burstRef.value) {
    const cx = origin.left + origin.width / 2
    const cy = origin.top + origin.height / 2
    const size = Math.max(origin.width, origin.height, 44)
    burstRef.value.style.left = `${cx - size / 2}px`
    burstRef.value.style.top = `${cy - size / 2}px`
    burstRef.value.style.width = `${size}px`
    burstRef.value.style.height = `${size}px`
    burstAnim = burstRef.value.animate(
      [
        { transform: 'scale(0.9)', opacity: 0.32 },
        { transform: 'scale(1.85)', opacity: 0 },
      ],
      { duration: 540, easing: 'cubic-bezier(0.16, 1, 0.3, 1)', fill: 'forwards' },
    )
  }

  const { fx, fy } = computeFloatOffset(cardEl)

  // 苹果风柔缓浮现：无撞击感、无回弹过冲，丝滑减速悬停落位
  activeAnim = cardEl.animate(
    [
      {
        transform: `translate3d(${fx}px, ${fy}px, 0) scale(0.955)`,
        opacity: 0,
        filter: 'blur(3px)',
        boxShadow: '0 8px 22px -10px rgba(15, 23, 42, 0.08)',
      },
      {
        transform: 'translate3d(0, 0, 0) scale(1)',
        opacity: 1,
        filter: 'blur(0px)',
        boxShadow: '0 24px 56px -16px rgba(15, 23, 42, 0.2), 0 6px 16px -6px rgba(15, 23, 42, 0.08)',
      },
    ],
    {
      duration: 480,
      easing: 'cubic-bezier(0.16, 1, 0.3, 1)',
      fill: 'both',
    },
  )

  try {
    await activeAnim.finished
    activeAnim.cancel()
    activeAnim = null
    emit('opened')
  } catch {
    // 动画被中途关闭打断
  }
}

async function runClose() {
  if (!mounted.value) return
  stopAnimation()
  contentVisible.value = false
  backdropActive.value = false

  const cardEl = cardRef.value
  if (!cardEl || isMotionDisabled()) {
    mounted.value = false
    document.body.style.overflow = ''
    emit('closed')
    return
  }

  const { fx } = computeFloatOffset(cardEl)

  // 对称轻柔下沉淡出
  activeAnim = cardEl.animate(
    [
      {
        transform: 'translate3d(0, 0, 0) scale(1)',
        opacity: 1,
      },
      {
        transform: `translate3d(${fx * 0.4}px, 14px, 0) scale(0.965)`,
        opacity: 0,
      },
    ],
    {
      duration: 280,
      easing: 'cubic-bezier(0.32, 0, 0.2, 1)',
      fill: 'forwards',
    },
  )

  try {
    await activeAnim.finished
  } catch {
    // 被重新打开打断
    return
  }
  activeAnim = null
  if (!props.modelValue) {
    mounted.value = false
    document.body.style.overflow = ''
    emit('closed')
  }
}

function requestClose() {
  emit('update:modelValue', false)
}

function onBackdropClick() {
  if (props.closeOnBackdrop) requestClose()
}

function onKeydown(e) {
  if (e.key === 'Escape' && props.modelValue) {
    requestClose()
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      window.addEventListener('keydown', onKeydown)
      runOpen()
    } else {
      window.removeEventListener('keydown', onKeydown)
      runClose()
    }
  },
  { immediate: true },
)

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  stopAnimation()
  document.body.style.overflow = ''
})
</script>

<template>
  <Teleport to="body">
    <div v-if="mounted" class="morph-root" role="dialog" aria-modal="true" :aria-label="title">
      <div
        class="morph-backdrop"
        :class="{ 'is-active': backdropActive }"
        @click="onBackdropClick"
      />

      <span ref="burstRef" class="morph-burst" aria-hidden="true" />

      <div class="morph-stage" @click.self="onBackdropClick">
        <div
          ref="cardRef"
          class="morph-card"
          :style="{ width, maxWidth: 'calc(100vw - 28px)' }"
        >
          <div class="morph-inner" :class="{ 'is-visible': contentVisible }">
            <header class="morph-header">
              <div class="morph-header__text">
                <h2 class="morph-title">{{ title }}</h2>
                <p v-if="subtitle" class="morph-subtitle">{{ subtitle }}</p>
              </div>
              <button
                type="button"
                class="morph-close"
                aria-label="关闭弹窗"
                @click="requestClose"
              >
                <el-icon><Close /></el-icon>
              </button>
            </header>

            <div class="morph-body">
              <slot v-if="!destroyOnClose || modelValue" />
            </div>

            <footer v-if="$slots.footer" class="morph-footer">
              <slot name="footer" />
            </footer>
          </div>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.morph-root {
  position: fixed;
  inset: 0;
  z-index: 1500;
}

.morph-backdrop {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.26);
  backdrop-filter: blur(0px);
  -webkit-backdrop-filter: blur(0px);
  opacity: 0;
  transition:
    opacity 420ms cubic-bezier(0.16, 1, 0.3, 1),
    backdrop-filter 440ms cubic-bezier(0.16, 1, 0.3, 1),
    -webkit-backdrop-filter 440ms cubic-bezier(0.16, 1, 0.3, 1);
}

.morph-backdrop.is-active {
  opacity: 1;
  backdrop-filter: blur(8px) saturate(140%);
  -webkit-backdrop-filter: blur(8px) saturate(140%);
}

.morph-burst {
  position: fixed;
  border-radius: 999px;
  background: radial-gradient(circle, rgba(79, 70, 229, 0.24) 0%, rgba(129, 140, 248, 0.1) 55%, transparent 75%);
  pointer-events: none;
  opacity: 0;
  z-index: 1;
  will-change: transform, opacity;
}

.morph-stage {
  position: fixed;
  inset: 0;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px 14px;
  overflow-y: auto;
}

.morph-card {
  position: relative;
  background: rgba(255, 255, 255, 0.96);
  border: 1px solid rgba(15, 23, 42, 0.08);
  border-radius: 20px;
  box-shadow: 0 24px 56px -16px rgba(15, 23, 42, 0.2), 0 6px 16px -6px rgba(15, 23, 42, 0.08);
  overflow: hidden;
  transform-origin: center center;
  will-change: transform, opacity, filter;
  max-height: calc(100vh - 40px);
  display: flex;
  flex-direction: column;
}

.morph-inner {
  display: flex;
  flex-direction: column;
  max-height: calc(100vh - 40px);
  opacity: 0;
  transform: translateY(6px);
  transition:
    opacity 380ms cubic-bezier(0.16, 1, 0.3, 1),
    transform 420ms cubic-bezier(0.16, 1, 0.3, 1);
}

.morph-inner.is-visible {
  opacity: 1;
  transform: translateY(0);
}

.morph-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  padding: 20px 24px 15px;
  border-bottom: 1px solid var(--border-subtle);
  flex-shrink: 0;
}

.morph-header__text {
  min-width: 0;
}

.morph-title {
  margin: 0;
  font-size: 16.5px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--text-primary);
  line-height: 1.35;
}

.morph-subtitle {
  margin: 3px 0 0;
  font-size: 12.5px;
  color: var(--text-tertiary);
}

.morph-close {
  appearance: none;
  border: none;
  background: var(--bg-subtle);
  color: var(--text-tertiary);
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
  transition:
    background-color 150ms var(--ease-out),
    color 150ms var(--ease-out),
    transform 150ms var(--ease-out);
}

.morph-close:hover {
  background: var(--bg-muted);
  color: var(--text-primary);
  transform: scale(1.06);
}

.morph-close:active {
  transform: scale(0.92);
}

.morph-body {
  padding: 20px 24px;
  overflow-y: auto;
  flex: 1;
}

.morph-footer {
  padding: 14px 24px 18px;
  border-top: 1px solid var(--border-subtle);
  background: #fafafa;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  flex-shrink: 0;
}

[data-motion='reduced'] .morph-inner {
  filter: none;
  transform: none;
  transition-duration: 0.01ms;
}
</style>
