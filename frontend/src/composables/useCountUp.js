// 轻量数字平滑递增组合式函数（零依赖，遵循 prefers-reduced-motion 与帧率无关采样）
import { onBeforeUnmount, ref, watch } from 'vue'

function isMotionDisabled() {
  return typeof document !== 'undefined' && document.documentElement?.dataset?.motion === 'reduced'
}

/**
 * 将响应式数字源平滑过渡到目标值，默认用于 KPI 与统计数字
 * @param {() => number | import('vue').Ref<number>} source 数字 getter 或 ref
 * @param {{ duration?: number, decimals?: number }} options 动画时长与小数位
 */
export function useCountUp(source, options = {}) {
  const { duration = 420, decimals = 0 } = options
  const getter = typeof source === 'function' ? source : () => source.value
  const initial = Number(getter() || 0)
  const display = ref(decimals > 0 ? Number(initial.toFixed(decimals)) : Math.round(initial))

  let rafId = 0

  function stop() {
    if (rafId) {
      cancelAnimationFrame(rafId)
      rafId = 0
    }
  }

  function animateTo(targetRaw) {
    stop()
    const target = Number.isFinite(Number(targetRaw)) ? Number(targetRaw) : 0
    const startVal = Number(display.value || 0)
    if (isMotionDisabled() || duration <= 0 || startVal === target) {
      display.value = decimals > 0 ? Number(target.toFixed(decimals)) : Math.round(target)
      return
    }

    const startTime = performance.now()
    function tick(now) {
      const elapsed = now - startTime
      const t = Math.min(1, Math.max(0, elapsed / duration))
      // 强 ease-out 曲线（1 - (1 - t)^3），起步快、结尾柔和减速
      const eased = 1 - Math.pow(1 - t, 3)
      const current = startVal + (target - startVal) * eased
      display.value = decimals > 0 ? Number(current.toFixed(decimals)) : Math.round(current)
      if (t < 1) {
        rafId = requestAnimationFrame(tick)
      } else {
        display.value = decimals > 0 ? Number(target.toFixed(decimals)) : Math.round(target)
        rafId = 0
      }
    }
    rafId = requestAnimationFrame(tick)
  }

  watch(getter, (next) => animateTo(next), { immediate: true })
  onBeforeUnmount(stop)

  return display
}
