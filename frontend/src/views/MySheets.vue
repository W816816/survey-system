<script setup>
// 我的答卷记录：按提交时间倒序展示本人历史提交，点击可进入只读回看
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowRight, Calendar, Clock, DocumentChecked } from '@element-plus/icons-vue'
import { listMySheets } from '@/api/survey'
import SkeletonBlock from '@/components/SkeletonBlock.vue'
import { useCountUp } from '@/composables/useCountUp'

const router = useRouter()
const loading = ref(false)
const sheets = ref([])
const totalCount = computed(() => sheets.value.length)
const animatedCount = useCountUp(totalCount, { duration: 360 })

function durationText(seconds) {
  if (seconds == null) return '未记录'
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  return minutes > 0 ? `${minutes} 分 ${rest} 秒` : `${rest} 秒`
}

async function load() {
  loading.value = true
  try {
    sheets.value = await listMySheets()
  } catch (error) {
    ElMessage.error(error.message || '加载我的答卷失败')
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <main class="sheets-main">
    <!-- 顶部 Hero 区域：与问卷广场保持像素级对齐，切换零抖动 -->
    <section class="sheets-hero">
      <div class="hero-left">
        <div class="hero-badge">
          <span class="hero-badge__dot" />
          <span>我的答卷</span>
        </div>
        <h1 class="hero-heading">回顾你已提交的问卷记录</h1>
        <p class="hero-sub">所有已完成问卷均按提交时间倒序安全存档，点击任意条目即可查看完整作答详情。</p>
      </div>

      <div class="hero-stats">
        <div class="hero-stat-pill hero-stat-pill--done">
          <span class="hero-stat-label">累计存档</span>
          <span class="hero-stat-value num">{{ animatedCount }}</span>
        </div>
      </div>
    </section>

    <section class="sheets-content">
      <!-- 首次加载骨架屏（等几何占位，零 CLS 跳动） -->
      <div v-if="loading && sheets.length === 0" class="sheet-list" aria-busy="true" aria-label="正在加载我的答卷">
        <div v-for="n in 3" :key="n" class="sheet-card sheet-card--skeleton">
          <SkeletonBlock width="42px" height="42px" radius="12px" />
          <div class="sheet-info">
            <SkeletonBlock width="46%" height="18px" radius="6px" />
            <div class="sheet-meta" style="margin-top: 10px">
              <SkeletonBlock width="140px" height="14px" radius="6px" />
              <SkeletonBlock width="84px" height="14px" radius="6px" />
            </div>
          </div>
          <SkeletonBlock width="68px" height="16px" radius="6px" />
        </div>
      </div>

      <div v-else-if="!loading && sheets.length === 0" class="empty-card page-card">
        <el-empty description="你还没有提交过任何问卷">
          <el-button type="primary" @click="router.push('/')">前往问卷广场</el-button>
        </el-empty>
      </div>

      <div v-else class="sheet-list">
        <article
          v-for="(row, idx) in sheets"
          :key="row.sheetId"
          class="sheet-card sheet-card--enter"
          :style="{ '--stagger-delay': `${Math.min(idx, 5) * 28}ms` }"
          tabindex="0"
          role="button"
          @click="router.push(`/result/${row.sheetId}`)"
          @keydown.enter.prevent="router.push(`/result/${row.sheetId}`)"
        >
          <div class="sheet-icon">
            <el-icon><DocumentChecked /></el-icon>
          </div>

          <div class="sheet-info">
            <h2 class="sheet-title">{{ row.surveyTitle }}</h2>
            <div class="sheet-meta">
              <span class="meta-item">
                <el-icon><Calendar /></el-icon>
                <span class="mono">{{ row.submitTime }}</span>
              </span>
              <span class="meta-item">
                <el-icon><Clock /></el-icon>
                <span class="num">用时 {{ durationText(row.durationSec) }}</span>
              </span>
            </div>
          </div>

          <div class="sheet-action">
            <span>查看详情</span>
            <el-icon class="sheet-arrow"><ArrowRight /></el-icon>
          </div>
        </article>
      </div>
    </section>
  </main>
</template>

<style scoped>
.sheets-main {
  max-width: var(--front-max-width);
  margin: 0 auto;
  padding: 36px 24px 64px;
}

.sheets-hero {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
  margin-bottom: 28px;
}

.hero-badge {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 4px 11px;
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-xs);
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
  margin-bottom: 12px;
}

.hero-badge__dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--success);
}

.hero-heading {
  margin: 0;
  font-size: 28px;
  font-weight: 680;
  letter-spacing: -0.03em;
  color: var(--text-primary);
  line-height: 1.25;
}

.hero-sub {
  margin: 8px 0 0;
  font-size: 14.5px;
  color: var(--text-tertiary);
  max-width: 560px;
}

.hero-stats {
  display: flex;
  gap: 10px;
}

.hero-stat-pill {
  display: flex;
  flex-direction: column;
  padding: 10px 16px;
  min-width: 104px;
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-xs);
}

.hero-stat-pill--done {
  background: var(--success-soft);
  border-color: var(--success-border);
}

.hero-stat-label {
  font-size: 11.5px;
  font-weight: 500;
  color: var(--text-tertiary);
}

.hero-stat-value {
  font-size: 22px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--text-primary);
  line-height: 1.25;
  margin-top: 2px;
}

.hero-stat-pill--done .hero-stat-value {
  color: var(--success-text);
}

.sheets-content {
  min-height: 220px;
}

.sheet-card--skeleton {
  cursor: default;
  pointer-events: none;
}

.sheet-card--enter {
  animation: fadeSlideUp 260ms var(--ease-out) both;
  animation-delay: var(--stagger-delay, 0ms);
}

.empty-card {
  padding: 48px 20px;
}

.sheet-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.sheet-card {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 18px 22px;
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-xs);
  cursor: pointer;
  transition:
    transform 180ms var(--ease-out),
    border-color 180ms var(--ease-out),
    box-shadow 200ms var(--ease-out);
}

.sheet-card:hover {
  transform: translateY(-2px);
  border-color: var(--accent-border);
  box-shadow: var(--shadow-md);
}

.sheet-icon {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  background: var(--success-soft);
  color: var(--success);
  border: 1px solid var(--success-border);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 19px;
  flex-shrink: 0;
}

.sheet-info {
  flex: 1;
  min-width: 0;
}

.sheet-title {
  margin: 0;
  font-size: 15.5px;
  font-weight: 620;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sheet-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  margin-top: 6px;
}

.meta-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12.5px;
  color: var(--text-tertiary);
}

.sheet-action {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  font-weight: 600;
  color: var(--accent);
  flex-shrink: 0;
}

.sheet-arrow {
  transition: transform 180ms var(--ease-out);
}

.sheet-card:hover .sheet-arrow {
  transform: translateX(3px);
}

@media (max-width: 760px) {
  .sheets-main {
    padding: 24px 16px 48px;
  }
  .hero-heading {
    font-size: 23px;
  }
}

@media (max-width: 640px) {
  .sheet-card {
    flex-wrap: wrap;
  }
  .sheet-action {
    width: 100%;
    justify-content: flex-end;
    padding-top: 8px;
    border-top: 1px solid var(--border-subtle);
  }
}
</style>
