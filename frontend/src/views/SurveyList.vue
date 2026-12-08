<script setup>
// 前台问卷广场：展示所有已发布问卷，支持分页；已完成问卷直接进入结果回看
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowRight, Check, Clock, Document } from '@element-plus/icons-vue'
import { listSurveys } from '@/api/survey'
import SkeletonBlock from '@/components/SkeletonBlock.vue'
import { useCountUp } from '@/composables/useCountUp'
import { isLogged } from '@/stores/session'

const router = useRouter()
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)

const completedCount = computed(() => rows.value.filter((r) => r.submitted).length)
const animatedTotal = useCountUp(total, { duration: 380 })
const animatedCompleted = useCountUp(completedCount, { duration: 380 })

function estimatedMinutes(questionCount) {
  const n = Number(questionCount || 0)
  return Math.max(1, Math.ceil(n * 0.4))
}

async function load() {
  loading.value = true
  try {
    const data = await listSurveys(page.value, size.value)
    rows.value = data.list || []
    total.value = Number(data.total || 0)
  } catch (error) {
    ElMessage.error(error.message || '加载问卷列表失败')
  } finally {
    loading.value = false
  }
}

function onPage(next) {
  page.value = next
  load()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function open(row) {
  if (row.submitted && row.sheetId) {
    router.push(`/result/${row.sheetId}`)
    return
  }
  router.push(`/answer/${row.id}`)
}

onMounted(load)
</script>

<template>
  <main class="plaza-main">
      <!-- 顶部 Hero 欢迎区 -->
      <section class="plaza-hero">
        <div class="hero-left">
          <div class="hero-badge">
            <span class="hero-badge__dot" />
            <span>问卷广场</span>
          </div>
          <h1 class="hero-heading">发现正在进行的调研与问卷</h1>
          <p class="hero-sub">
            {{ isLogged() ? '选择任意问卷开始作答，已完成的问卷支持随时回看提交记录。' : '自由浏览全部开放问卷，登录后即可参与填写并保存你的作答记录。' }}
          </p>
        </div>

        <div class="hero-stats">
          <div class="hero-stat-pill">
            <span class="hero-stat-label">开放问卷</span>
            <span class="hero-stat-value num">{{ animatedTotal }}</span>
          </div>
          <div v-if="isLogged()" class="hero-stat-pill hero-stat-pill--done">
            <span class="hero-stat-label">本页已完成</span>
            <span class="hero-stat-value num">{{ animatedCompleted }}</span>
          </div>
        </div>
      </section>

      <!-- 问卷卡片列表 -->
      <section class="plaza-content" :class="{ 'is-refetching': loading && rows.length > 0 }">
        <!-- 首次加载骨架屏（等几何占位，零 CLS 跳动） -->
        <div v-if="loading && rows.length === 0" class="survey-grid" aria-busy="true" aria-label="正在加载问卷">
          <div v-for="n in 4" :key="n" class="survey-card survey-card--skeleton">
            <div class="card-top">
              <SkeletonBlock width="68px" height="22px" radius="999px" />
              <SkeletonBlock width="32px" height="14px" radius="6px" />
            </div>
            <SkeletonBlock width="78%" height="22px" radius="7px" />
            <div class="sk-desc">
              <SkeletonBlock width="100%" height="14px" radius="6px" />
              <SkeletonBlock width="66%" height="14px" radius="6px" />
            </div>
            <div class="card-footer">
              <div class="card-meta">
                <SkeletonBlock width="52px" height="15px" radius="6px" />
                <SkeletonBlock width="72px" height="15px" radius="6px" />
              </div>
              <SkeletonBlock width="68px" height="16px" radius="6px" />
            </div>
          </div>
        </div>

        <div v-else-if="!loading && rows.length === 0" class="empty-card page-card">
          <el-empty description="当前暂无开放中的问卷，稍后再来看看吧" />
        </div>

        <div v-else class="survey-grid">
          <article
            v-for="(row, idx) in rows"
            :key="row.id"
            class="survey-card survey-card--enter"
            :class="{ 'is-done': row.submitted }"
            :style="{ '--stagger-delay': `${Math.min(idx, 5) * 32}ms` }"
            tabindex="0"
            role="button"
            @click="open(row)"
            @keydown.enter.prevent="open(row)"
            @keydown.space.prevent="open(row)"
          >
            <div class="card-top">
              <span
                class="status-pill"
                :class="row.submitted ? 'status-pill--success' : 'status-pill--accent'"
              >
                <span class="dot" />
                {{ row.submitted ? '已完成' : '进行中' }}
              </span>
              <span class="card-id mono">#{{ row.id }}</span>
            </div>

            <h2 class="card-title">{{ row.title }}</h2>
            <p class="card-desc">
              {{ row.description || '点击查看问卷详情并参与作答。' }}
            </p>

            <div class="card-footer">
              <div class="card-meta">
                <span class="meta-chip">
                  <el-icon><Document /></el-icon>
                  <span class="num">{{ row.questionCount }} 题</span>
                </span>
                <span class="meta-chip">
                  <el-icon><Clock /></el-icon>
                  <span class="num">约 {{ estimatedMinutes(row.questionCount) }} 分钟</span>
                </span>
              </div>

              <span class="card-cta" :class="{ 'is-done': row.submitted }">
                <el-icon v-if="row.submitted"><Check /></el-icon>
                <span>{{ row.submitted ? '查看结果' : '开始填写' }}</span>
                <el-icon class="cta-arrow"><ArrowRight /></el-icon>
              </span>
            </div>
          </article>
        </div>

        <div v-if="total > size" class="pager-wrap">
          <el-pagination
            layout="total, prev, pager, next"
            :total="total"
            :page-size="size"
            :current-page="page"
            @current-change="onPage"
          />
        </div>
      </section>
  </main>
</template>

<style scoped>
.plaza-main {
  max-width: var(--front-max-width);
  margin: 0 auto;
  padding: 36px 24px 64px;
}

.plaza-hero {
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
  background: var(--accent);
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

.plaza-content {
  min-height: 220px;
  transition: opacity 180ms var(--ease-out);
}

.plaza-content.is-refetching {
  opacity: 0.6;
  pointer-events: none;
}

.survey-card--skeleton {
  cursor: default;
  pointer-events: none;
}

.sk-desc {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 12px;
  flex: 1;
}

.survey-card--enter {
  animation: fadeSlideUp 280ms var(--ease-out) both;
  animation-delay: var(--stagger-delay, 0ms);
}

.empty-card {
  padding: 40px 20px;
}

.survey-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.survey-card {
  position: relative;
  display: flex;
  flex-direction: column;
  padding: 22px 22px 18px;
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-xs);
  cursor: pointer;
  transition:
    transform 220ms var(--ease-out),
    border-color 200ms var(--ease-out),
    box-shadow 240ms var(--ease-out);
}

.survey-card:hover {
  transform: translateY(-3px);
  border-color: var(--accent-border);
  box-shadow: var(--shadow-md);
}

.survey-card:active {
  transform: translateY(-1px) scale(0.995);
}

.survey-card.is-done:hover {
  border-color: var(--success-border);
}

.card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 14px;
}

.card-id {
  font-size: 12px;
  color: var(--text-muted);
}

.card-title {
  margin: 0;
  font-size: 17px;
  font-weight: 630;
  letter-spacing: -0.02em;
  color: var(--text-primary);
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.card-desc {
  margin: 8px 0 0;
  font-size: 13.5px;
  line-height: 1.6;
  color: var(--text-secondary);
  flex: 1;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.card-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px solid var(--border-subtle);
}

.card-meta {
  display: flex;
  align-items: center;
  gap: 12px;
}

.meta-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12.5px;
  color: var(--text-tertiary);
}

.card-cta {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 13px;
  font-weight: 600;
  color: var(--accent);
}

.card-cta.is-done {
  color: var(--success-text);
}

.cta-arrow {
  transition: transform 180ms var(--ease-out);
}

.survey-card:hover .cta-arrow {
  transform: translateX(3px);
}

.pager-wrap {
  display: flex;
  justify-content: center;
  margin-top: 28px;
}

@media (max-width: 760px) {
  .plaza-main {
    padding: 24px 16px 48px;
  }
  .hero-heading {
    font-size: 23px;
  }
  .survey-grid {
    grid-template-columns: 1fr;
  }
}
</style>
