<script setup>
// 管理端数据概览：展示问卷规模统计、状态分布与最近问卷快捷入口
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  ArrowRight,
  CircleCheck,
  CircleClose,
  DataAnalysis,
  Document,
  EditPen,
  Files,
  User,
} from '@element-plus/icons-vue'
import { listSurveys } from '@/api/admin'
import SkeletonBlock from '@/components/SkeletonBlock.vue'
import { useCountUp } from '@/composables/useCountUp'
import { SURVEY_CLOSED, SURVEY_DRAFT, SURVEY_PUBLISHED, SURVEY_STATUS_LABEL } from '@/constants'

const router = useRouter()
const loading = ref(false)
const initialized = ref(false)
const stats = ref({ all: 0, draft: 0, published: 0, closed: 0 })
const recent = ref([])

const animAll = useCountUp(() => stats.value.all, { duration: 420 })
const animPublished = useCountUp(() => stats.value.published, { duration: 440 })
const animDraft = useCountUp(() => stats.value.draft, { duration: 440 })
const animClosed = useCountUp(() => stats.value.closed, { duration: 440 })

const cards = computed(() => {
  const total = stats.value.all || 0
  const pct = (v) => (total > 0 ? Math.round((v / total) * 100) : 0)
  return [
    {
      key: 'all',
      label: '问卷总数',
      value: animAll.value,
      sub: '平台累计创建',
      percent: total > 0 ? 100 : 0,
      tone: 'accent',
      icon: Document,
    },
    {
      key: 'published',
      label: '已发布',
      value: animPublished.value,
      sub: `占比 ${pct(stats.value.published)}%`,
      percent: pct(stats.value.published),
      tone: 'success',
      icon: CircleCheck,
    },
    {
      key: 'draft',
      label: '草稿中',
      value: animDraft.value,
      sub: `占比 ${pct(stats.value.draft)}%`,
      percent: pct(stats.value.draft),
      tone: 'info',
      icon: EditPen,
    },
    {
      key: 'closed',
      label: '已关闭',
      value: animClosed.value,
      sub: `占比 ${pct(stats.value.closed)}%`,
      percent: pct(stats.value.closed),
      tone: 'warning',
      icon: CircleClose,
    },
  ]
})

function statusClass(status) {
  if (status === SURVEY_PUBLISHED) return 'status-pill--success'
  if (status === SURVEY_CLOSED) return 'status-pill--warning'
  return 'status-pill--info'
}

const count = async (status) => Number((await listSurveys('admin', { status, page: 1, size: 1 })).total || 0)

async function load() {
  loading.value = true
  try {
    const [all, draft, published, closed, page] = await Promise.all([
      count(null),
      count(SURVEY_DRAFT),
      count(SURVEY_PUBLISHED),
      count(SURVEY_CLOSED),
      listSurveys('admin', { page: 1, size: 6 }),
    ])
    stats.value = { all, draft, published, closed }
    recent.value = page.list || []
  } catch (error) {
    ElMessage.error(error.message || '加载概览失败')
  } finally {
    loading.value = false
    initialized.value = true
  }
}

onMounted(load)
</script>

<template>
  <div class="dashboard">
    <header class="section-header">
      <div>
        <h1 class="section-title">数据概览</h1>
        <p class="section-subtitle">掌握平台问卷状态分布、快速管理近期项目</p>
      </div>
      <div class="header-actions">
        <el-button @click="router.push('/admin/sheets')">
          <el-icon style="margin-right: 5px"><Files /></el-icon>
          查看答卷
        </el-button>
        <el-button type="primary" @click="router.push('/admin/surveys')">
          管理全部问卷
          <el-icon style="margin-left: 4px"><ArrowRight /></el-icon>
        </el-button>
      </div>
    </header>

    <!-- 首次加载 KPI 骨架屏 -->
    <section v-if="loading && !initialized" class="kpi-grid" aria-busy="true" aria-label="正在加载数据概览">
      <div v-for="n in 4" :key="n" class="kpi-card kpi-card--skeleton">
        <div class="kpi-top">
          <SkeletonBlock width="64px" height="14px" radius="6px" />
          <SkeletonBlock width="32px" height="32px" radius="9px" />
        </div>
        <div style="margin-top: 14px">
          <SkeletonBlock width="52px" height="30px" radius="8px" />
        </div>
        <div class="kpi-foot">
          <SkeletonBlock width="100%" height="5px" radius="999px" />
          <SkeletonBlock width="48px" height="12px" radius="6px" />
        </div>
      </div>
    </section>

    <!-- 4 张 KPI 卡片 -->
    <section v-else class="kpi-grid">
      <article
        v-for="(card, idx) in cards"
        :key="card.key"
        class="kpi-card kpi-card--enter"
        :class="`kpi-card--${card.tone}`"
        :style="{ '--stagger-delay': `${idx * 35}ms` }"
        @click="router.push('/admin/surveys')"
      >
        <div class="kpi-top">
          <span class="kpi-label">{{ card.label }}</span>
          <span class="kpi-icon"><el-icon><component :is="card.icon" /></el-icon></span>
        </div>
        <div class="kpi-value num">{{ card.value }}</div>
        <div class="kpi-foot">
          <div class="kpi-bar">
            <div
              class="kpi-bar__fill"
              :style="{ transform: `scaleX(${card.percent / 100})` }"
            />
          </div>
          <span class="kpi-sub num">{{ card.sub }}</span>
        </div>
      </article>
    </section>

    <!-- 快捷导航 -->
    <section class="quick-grid">
      <button type="button" class="quick-tile" @click="router.push('/admin/surveys')">
        <span class="quick-icon quick-icon--accent"><el-icon><Document /></el-icon></span>
        <span class="quick-text">
          <span class="quick-title">问卷管理</span>
          <span class="quick-sub">创建草稿、设计题目与发布控制</span>
        </span>
        <el-icon class="quick-arrow"><ArrowRight /></el-icon>
      </button>

      <button type="button" class="quick-tile" @click="router.push('/admin/sheets')">
        <span class="quick-icon quick-icon--success"><el-icon><Files /></el-icon></span>
        <span class="quick-text">
          <span class="quick-title">答卷归档与导出</span>
          <span class="quick-sub">按问卷与时间检索并导出 CSV 数据</span>
        </span>
        <el-icon class="quick-arrow"><ArrowRight /></el-icon>
      </button>

      <button type="button" class="quick-tile" @click="router.push('/admin/users')">
        <span class="quick-icon quick-icon--ink"><el-icon><User /></el-icon></span>
        <span class="quick-text">
          <span class="quick-title">用户与发布权限</span>
          <span class="quick-sub">维护账号状态、密码重置与授权</span>
        </span>
        <el-icon class="quick-arrow"><ArrowRight /></el-icon>
      </button>
    </section>

    <!-- 最近问卷表 -->
    <section class="panel-card">
      <div class="panel-head">
        <div>
          <h2 class="panel-title">最近问卷</h2>
          <p class="panel-sub">展示最新更新或创建的问卷项目</p>
        </div>
        <el-button link type="primary" @click="router.push('/admin/surveys')">
          查看全部
          <el-icon style="margin-left: 3px"><ArrowRight /></el-icon>
        </el-button>
      </div>

      <el-empty v-if="recent.length === 0" description="还没有创建任何问卷">
        <el-button type="primary" @click="router.push('/admin/surveys')">前往创建</el-button>
      </el-empty>

      <el-table v-else :data="recent" class="recent-table">
        <el-table-column prop="title" label="问卷标题" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="row-title" @click="router.push(`/admin/surveys/${row.id}`)">{{ row.title }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <span class="status-pill" :class="statusClass(row.status)">
              <span class="dot" />
              {{ row.statusName || SURVEY_STATUS_LABEL[row.status] || '未知' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="题目" width="88" align="center">
          <template #default="{ row }">
            <span class="num count-cell">{{ row.questionCount }}</span>
          </template>
        </el-table-column>
        <el-table-column label="答卷" width="88" align="center">
          <template #default="{ row }">
            <span class="num count-cell">{{ row.sheetCount }}</span>
          </template>
        </el-table-column>
        <el-table-column label="快捷操作" width="190" align="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="router.push(`/admin/surveys/${row.id}`)">编辑</el-button>
            <el-button link type="primary" @click="router.push(`/admin/surveys/${row.id}/questions`)">题目</el-button>
            <el-button link type="primary" @click="router.push(`/admin/surveys/${row.id}/stat`)">
              <el-icon style="margin-right: 2px"><DataAnalysis /></el-icon>统计
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>
  </div>
</template>

<style scoped>
.header-actions {
  display: flex;
  gap: 8px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 18px;
}

.kpi-card {
  padding: 20px;
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-xs);
  cursor: pointer;
  transition: transform 180ms var(--ease-out), border-color 180ms var(--ease-out), box-shadow 200ms var(--ease-out);
}

.kpi-card:hover {
  transform: translateY(-2px);
  border-color: var(--border-default);
  box-shadow: var(--shadow-md);
}

.kpi-card:active {
  transform: translateY(0) scale(0.985);
}

.kpi-card--skeleton {
  cursor: default;
  pointer-events: none;
}

.kpi-card--enter {
  animation: fadeSlideUp 280ms var(--ease-out) both;
  animation-delay: var(--stagger-delay, 0ms);
}

.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.kpi-label {
  font-size: 13px;
  font-weight: 550;
  color: var(--text-tertiary);
}

.kpi-icon {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
}

.kpi-card--accent .kpi-icon { background: var(--accent-soft); color: var(--accent); }
.kpi-card--success .kpi-icon { background: var(--success-soft); color: var(--success); }
.kpi-card--info .kpi-icon { background: var(--info-soft); color: var(--info); }
.kpi-card--warning .kpi-icon { background: var(--warning-soft); color: var(--warning); }

.kpi-value {
  margin-top: 12px;
  font-size: 30px;
  font-weight: 700;
  letter-spacing: -0.03em;
  color: var(--text-primary);
  line-height: 1.15;
}

.kpi-foot {
  margin-top: 14px;
  display: flex;
  align-items: center;
  gap: 10px;
}

.kpi-bar {
  flex: 1;
  height: 5px;
  border-radius: 999px;
  background: var(--bg-subtle);
  overflow: hidden;
}

.kpi-bar__fill {
  width: 100%;
  height: 100%;
  border-radius: 999px;
  transform-origin: left center;
  transition: transform 460ms var(--ease-out);
  will-change: transform;
}

@starting-style {
  .kpi-bar__fill {
    transform: scaleX(0);
  }
}

.kpi-card--accent .kpi-bar__fill { background: var(--accent); }
.kpi-card--success .kpi-bar__fill { background: var(--success); }
.kpi-card--info .kpi-bar__fill { background: #94a3b8; }
.kpi-card--warning .kpi-bar__fill { background: var(--warning); }

.kpi-sub {
  font-size: 11.5px;
  color: var(--text-tertiary);
  white-space: nowrap;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 20px;
}

.quick-tile {
  appearance: none;
  text-align: left;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-xs);
  cursor: pointer;
  transition: border-color 160ms var(--ease-out), box-shadow 180ms var(--ease-out), transform 160ms var(--ease-out);
}

.quick-tile:hover {
  border-color: var(--accent-border);
  box-shadow: var(--shadow-sm);
  transform: translateY(-1px);
}

.quick-tile:active {
  transform: scale(0.985);
}

.quick-icon {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
  flex-shrink: 0;
}

.quick-icon--accent { background: var(--accent-soft); color: var(--accent); }
.quick-icon--success { background: var(--success-soft); color: var(--success); }
.quick-icon--ink { background: var(--bg-muted); color: var(--ink); }

.quick-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.quick-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-primary);
}

.quick-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-tertiary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.quick-arrow {
  color: var(--text-muted);
  transition: transform 160ms var(--ease-out), color 160ms var(--ease-out);
}

.quick-tile:hover .quick-arrow {
  transform: translateX(3px);
  color: var(--accent);
}

.panel-card {
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-xs);
  overflow: hidden;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 20px 14px;
  border-bottom: 1px solid var(--border-subtle);
}

.panel-title {
  margin: 0;
  font-size: 15.5px;
  font-weight: 620;
  color: var(--text-primary);
}

.panel-sub {
  margin: 2px 0 0;
  font-size: 12.5px;
  color: var(--text-tertiary);
}

.row-title {
  font-weight: 550;
  color: var(--text-primary);
  cursor: pointer;
}

.row-title:hover {
  color: var(--accent);
}

.count-cell {
  font-weight: 600;
  color: var(--text-secondary);
}

@media (max-width: 960px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .quick-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 540px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }
}
</style>
