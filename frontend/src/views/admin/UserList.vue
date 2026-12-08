<script setup>
// 管理员用户管理：支持筛选分页、新增用户、启用/禁用、重置密码与发布权限授权
// 全程使用 Vue 模板转义（绝不使用 v-html），绝不回显密码
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, RefreshLeft, Search } from '@element-plus/icons-vue'
import {
  createUser,
  listUsers,
  resetUserPassword,
  updateUserCanPublish,
  updateUserStatus,
} from '@/api/admin'
import {
  PASSWORD_MAX,
  PASSWORD_MIN,
  ROLE_ADMIN,
  ROLE_USER,
  USERNAME_MAX,
  USERNAME_MIN,
} from '@/constants'
import MorphBubbleModal from '@/components/MorphBubbleModal.vue'
import SlidingTabs from '@/components/SlidingTabs.vue'
import { session } from '@/stores/session'

const roleFilterTabs = [
  { label: '全部角色', value: '' },
  { label: '管理员', value: ROLE_ADMIN },
  { label: '普通用户', value: ROLE_USER },
]

const statusFilterTabs = [
  { label: '全部状态', value: '' },
  { label: '已启用', value: 1 },
  { label: '已禁用', value: 0 },
]

const formRoleTabs = [
  { label: '普通用户', value: ROLE_USER },
  { label: '管理员', value: ROLE_ADMIN },
]

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const filters = reactive({
  keyword: '',
  role: '',
  status: '',
})

const pendingPublishId = ref(null)
const pendingStatusId = ref(null)

// 自适应表格最大高度，确保表头吸顶并启用表格内部纵向滚动条
const tableMaxHeight = ref(480)
function updateTableMaxHeight() {
  tableMaxHeight.value = Math.max(340, window.innerHeight - 340)
}

// 新增用户气泡卡片弹窗
const createVisible = ref(false)
const createOrigin = ref(null)
const creating = ref(false)
const createFormRef = ref(null)
const createForm = reactive({
  username: '',
  password: '',
  role: ROLE_USER,
  canPublish: false,
})

const createRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    {
      min: USERNAME_MIN,
      max: USERNAME_MAX,
      message: `用户名长度需为 ${USERNAME_MIN}~${USERNAME_MAX} 位`,
      trigger: 'blur',
    },
  ],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    {
      min: PASSWORD_MIN,
      max: PASSWORD_MAX,
      message: `密码长度需为 ${PASSWORD_MIN}~${PASSWORD_MAX} 位`,
      trigger: 'blur',
    },
  ],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }],
}

// 重置密码气泡卡片弹窗
const resetVisible = ref(false)
const resetOrigin = ref(null)
const resetting = ref(false)
const resetFormRef = ref(null)
const resetTarget = ref(null)
const resetForm = reactive({
  password: '',
  confirmPassword: '',
})

const resetRules = {
  password: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    {
      min: PASSWORD_MIN,
      max: PASSWORD_MAX,
      message: `密码长度需为 ${PASSWORD_MIN}~${PASSWORD_MAX} 位`,
      trigger: 'blur',
    },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== resetForm.password) {
          callback(new Error('两次输入的新密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur',
    },
  ],
}

const isSelf = (row) => session.uid != null && Number(row.id) === Number(session.uid)

function initials(name) {
  const s = String(name || '?').trim()
  return s ? s.slice(0, 1).toUpperCase() : '?'
}

async function load() {
  loading.value = true
  try {
    const data = await listUsers({
      keyword: filters.keyword.trim(),
      role: filters.role,
      status: filters.status === '' ? null : filters.status,
      page: page.value,
      size: size.value,
    })
    rows.value = data.list || []
    total.value = Number(data.total || 0)
  } catch (error) {
    ElMessage.error(error.message || '加载用户列表失败')
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function resetFilters() {
  filters.keyword = ''
  filters.role = ''
  filters.status = ''
  page.value = 1
  load()
}

function onPage(next) {
  page.value = next
  load()
}

function onSizeChange(next) {
  size.value = next
  page.value = 1
  load()
}

function captureOrigin(event) {
  const el = event?.target?.closest?.('button, a, [role="button"]') || event?.currentTarget
  if (!el || !el.getBoundingClientRect) return null
  const r = el.getBoundingClientRect()
  return { left: r.left, top: r.top, width: r.width, height: r.height }
}

function openCreate(event) {
  createOrigin.value = captureOrigin(event)
  createForm.username = ''
  createForm.password = ''
  createForm.role = ROLE_USER
  createForm.canPublish = false
  createVisible.value = true
  createFormRef.value?.clearValidate()
}

async function onCreate() {
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) return
  creating.value = true
  try {
    await createUser({
      username: createForm.username.trim(),
      password: createForm.password,
      role: createForm.role,
      canPublish: createForm.canPublish,
    })
    ElMessage.success('新用户已创建')
    createForm.password = ''
    createVisible.value = false
    page.value = 1
    await load()
  } catch (error) {
    ElMessage.error(error.message || '创建用户失败')
  } finally {
    creating.value = false
  }
}

async function onToggleStatus(row) {
  const nextStatus = row.status === 1 ? 0 : 1
  const actionLabel = nextStatus === 0 ? '禁用' : '启用'
  if (nextStatus === 0 && isSelf(row)) {
    ElMessage.warning('不能禁用当前登录的管理员账号')
    return
  }
  try {
    await ElMessageBox.confirm(
      nextStatus === 0
        ? `确定禁用用户「${row.username}」？禁用后该账号将无法登录，已登录会话也会失效。`
        : `确定重新启用用户「${row.username}」？`,
      `${actionLabel}用户`,
      { type: nextStatus === 0 ? 'warning' : 'info', confirmButtonText: actionLabel, cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  pendingStatusId.value = row.id
  try {
    const updated = await updateUserStatus(row.id, nextStatus)
    row.status = updated.status
    ElMessage.success(`已${actionLabel}用户「${row.username}」`)
  } catch (error) {
    ElMessage.error(error.message || `${actionLabel}失败`)
    await load()
  } finally {
    pendingStatusId.value = null
  }
}

async function onToggleCanPublish(row, nextVal) {
  const previous = row.canPublish
  row.canPublish = nextVal
  pendingPublishId.value = row.id
  try {
    const updated = await updateUserCanPublish(row.id, nextVal)
    row.canPublish = Boolean(updated.canPublish)
    ElMessage.success(nextVal ? `已授予「${row.username}」问卷发布权` : `已收回「${row.username}」问卷发布权`)
  } catch (error) {
    row.canPublish = previous
    ElMessage.error(error.message || '更新发布权限失败')
  } finally {
    pendingPublishId.value = null
  }
}

function openResetPassword(row, event) {
  resetOrigin.value = captureOrigin(event)
  resetTarget.value = row
  resetForm.password = ''
  resetForm.confirmPassword = ''
  resetVisible.value = true
  resetFormRef.value?.clearValidate()
}

async function onResetPassword() {
  if (!resetTarget.value) return
  const valid = await resetFormRef.value.validate().catch(() => false)
  if (!valid) return
  resetting.value = true
  try {
    await resetUserPassword(resetTarget.value.id, resetForm.password)
    ElMessage.success(`已重置「${resetTarget.value.username}」的密码`)
    resetForm.password = ''
    resetForm.confirmPassword = ''
    resetVisible.value = false
  } catch (error) {
    ElMessage.error(error.message || '重置密码失败')
  } finally {
    resetting.value = false
  }
}

onMounted(() => {
  updateTableMaxHeight()
  window.addEventListener('resize', updateTableMaxHeight, { passive: true })
  load()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', updateTableMaxHeight)
})
</script>

<template>
  <div v-loading="loading" class="users-page">
    <header class="section-header">
      <div>
        <h1 class="section-title">用户管理</h1>
        <p class="section-subtitle">维护平台账号、启用状态、密码安全与问卷发布授权</p>
      </div>
      <el-button type="primary" @click="openCreate($event)">
        <el-icon style="margin-right: 5px"><Plus /></el-icon>
        新增用户
      </el-button>
    </header>

    <!-- 筛选工具栏（苹果弹簧滑动选中框） -->
    <section class="toolbar-card page-card">
      <div class="filter-row">
        <SlidingTabs
          v-model="filters.role"
          :options="roleFilterTabs"
          aria-label="按角色筛选"
          @change="search"
        />

        <SlidingTabs
          v-model="filters.status"
          :options="statusFilterTabs"
          aria-label="按状态筛选"
          @change="search"
        />

        <div class="filter-spacer" />

        <el-input
          v-model="filters.keyword"
          placeholder="搜索用户名..."
          :prefix-icon="Search"
          clearable
          style="width: 210px"
          @keyup.enter="search"
          @clear="search"
        />

        <div class="filter-actions">
          <el-button @click="search">查询</el-button>
          <el-button @click="resetFilters">
            <el-icon style="margin-right: 4px"><RefreshLeft /></el-icon>
            重置
          </el-button>
        </div>
      </div>
    </section>

    <!-- 用户列表卡 -->
    <section class="table-card page-card">
      <el-table
        :data="rows"
        :max-height="tableMaxHeight"
        scrollbar-always-on
        class="table admin-data-table"
      >
        <el-table-column prop="id" label="ID" min-width="88" align="center" header-align="center">
          <template #default="{ row }">
            <span class="mono id-text">#{{ row.id }}</span>
          </template>
        </el-table-column>

        <el-table-column label="用户" min-width="196" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="user-cell">
              <span class="user-avatar" :class="{ 'is-admin': row.role === ROLE_ADMIN }">
                {{ initials(row.username) }}
              </span>
              <span class="user-name">{{ row.username }}</span>
              <span v-if="isSelf(row)" class="self-badge">我</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="角色" min-width="124" align="center" header-align="center">
          <template #default="{ row }">
            <el-tag :type="row.role === ROLE_ADMIN ? 'primary' : 'info'" size="small">
              {{ row.role === ROLE_ADMIN ? '管理员' : '普通用户' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="问卷发布权" min-width="128" align="center" header-align="center">
          <template #default="{ row }">
            <el-switch
              class="publish-switch"
              :model-value="row.canPublish"
              :loading="pendingPublishId === row.id"
              inline-prompt
              :width="52"
              active-text="on"
              inactive-text="off"
              @change="(val) => onToggleCanPublish(row, val)"
            />
          </template>
        </el-table-column>

        <el-table-column label="账号状态" min-width="96" align="center" header-align="center">
          <template #default="{ row }">
            <span
              class="status-light"
              :class="row.status === 1 ? 'status-light--on' : 'status-light--off'"
              role="img"
              :aria-label="row.status === 1 ? '已启用' : '已禁用'"
            />
          </template>
        </el-table-column>

        <el-table-column label="创建时间" min-width="196" align="center" header-align="center">
          <template #default="{ row }">
            <span class="mono time-text">{{ row.createTime }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="178" align="center" header-align="center">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button link type="primary" class="action-link" @click="openResetPassword(row, $event)">重置密码</el-button>
              <span class="action-sep" aria-hidden="true" />
              <el-button
                link
                class="action-link"
                :type="row.status === 1 ? 'danger' : 'success'"
                :loading="pendingStatusId === row.id"
                :disabled="row.status === 1 && isSelf(row)"
                @click="onToggleStatus(row)"
              >
                {{ row.status === 1 ? '禁用' : '启用' }}
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="table-footer">
        <el-pagination
          layout="total, sizes, prev, pager, next"
          :total="total"
          :page-size="size"
          :current-page="page"
          :page-sizes="[10, 20, 50]"
          @current-change="onPage"
          @size-change="onSizeChange"
        />
      </div>
    </section>

    <!-- 新增用户：从按钮处释放苹果气泡卡片 -->
    <MorphBubbleModal
      v-model="createVisible"
      title="新增用户"
      subtitle="创建新的平台成员账号并配置权限"
      width="460px"
      :origin-rect="createOrigin"
      destroy-on-close
    >
      <el-form
        ref="createFormRef"
        :model="createForm"
        :rules="createRules"
        label-position="top"
        autocomplete="off"
        @submit.prevent="onCreate"
      >
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model.trim="createForm.username"
            name="new-user-username"
            autocomplete="off"
            :maxlength="USERNAME_MAX"
            placeholder="请输入 3~50 位唯一用户名"
            clearable
          />
        </el-form-item>

        <el-form-item label="初始密码" prop="password">
          <el-input
            v-model="createForm.password"
            name="new-user-password"
            type="password"
            autocomplete="new-password"
            :maxlength="PASSWORD_MAX"
            show-password
            :placeholder="`请输入 ${PASSWORD_MIN}~${PASSWORD_MAX} 位密码`"
          />
        </el-form-item>

        <el-form-item label="账号角色" prop="role">
          <SlidingTabs
            v-model="createForm.role"
            :options="formRoleTabs"
            aria-label="选择账号角色"
          />
        </el-form-item>

        <el-form-item label="问卷发布权限">
          <div class="publish-switch-row">
            <el-switch
              v-model="createForm.canPublish"
              class="publish-switch"
              inline-prompt
              :width="52"
              active-text="on"
              inactive-text="off"
            />
            <span class="dialog-tip">开启后允许创建并发布自己的问卷</span>
          </div>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="onCreate">确认创建</el-button>
      </template>
    </MorphBubbleModal>

    <!-- 重置密码：从被点击行按钮释放气泡卡片 -->
    <MorphBubbleModal
      v-model="resetVisible"
      :title="`重置密码 · ${resetTarget ? resetTarget.username : ''}`"
      subtitle="设置新密码后原有会话将要求重新校验"
      width="440px"
      :origin-rect="resetOrigin"
      destroy-on-close
    >
      <el-form
        ref="resetFormRef"
        :model="resetForm"
        :rules="resetRules"
        label-position="top"
        autocomplete="off"
        @submit.prevent="onResetPassword"
      >
        <el-form-item label="新密码" prop="password">
          <el-input
            v-model="resetForm.password"
            name="reset-new-password"
            type="password"
            autocomplete="new-password"
            :maxlength="PASSWORD_MAX"
            show-password
            :placeholder="`请输入 ${PASSWORD_MIN}~${PASSWORD_MAX} 位新密码`"
          />
        </el-form-item>

        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input
            v-model="resetForm.confirmPassword"
            name="reset-confirm-password"
            type="password"
            autocomplete="new-password"
            :maxlength="PASSWORD_MAX"
            show-password
            placeholder="请再次输入新密码"
          />
        </el-form-item>
      </el-form>

      <p class="dialog-tip">新密码将安全加密保存，提交后不会再次回显明文密码。</p>

      <template #footer>
        <el-button @click="resetVisible = false">取消</el-button>
        <el-button type="primary" :loading="resetting" @click="onResetPassword">确认重置</el-button>
      </template>
    </MorphBubbleModal>
  </div>
</template>

<style scoped>
.toolbar-card {
  padding: 14px 18px;
  margin-bottom: 16px;
}

.filter-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.filter-spacer {
  flex: 1;
  min-width: 8px;
}

.filter-actions {
  display: inline-flex;
  gap: 8px;
}

.table-card {
  overflow: hidden;
}

.id-text {
  font-size: 12.5px;
  color: var(--text-tertiary);
}

.user-cell {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  max-width: 100%;
}

.user-avatar {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  background: var(--bg-muted);
  color: var(--text-primary);
  font-size: 12px;
  font-weight: 650;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.user-avatar.is-admin {
  background: var(--ink);
  color: #ffffff;
}

.user-name {
  font-weight: 550;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.self-badge {
  padding: 0 6px;
  height: 18px;
  line-height: 18px;
  border-radius: var(--radius-pill);
  background: var(--accent-soft);
  color: var(--accent-text);
  font-size: 11px;
  font-weight: 650;
  flex-shrink: 0;
}

.time-text {
  font-size: 12.5px;
  color: var(--text-secondary);
  white-space: nowrap;
}

.table-actions {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  white-space: nowrap;
}

.action-link {
  padding: 4px 6px;
  margin: 0 !important;
  white-space: nowrap;
}

.action-sep {
  width: 1px;
  height: 12px;
  background: var(--border-default);
  flex-shrink: 0;
}

.table-footer {
  display: flex;
  justify-content: flex-end;
  padding: 14px 18px;
  border-top: 1px solid var(--border-subtle);
  background: #fafafa;
}

.publish-switch :deep(.el-switch__inner-wrapper) {
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.02em;
  line-height: 1;
}

.publish-switch-row {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.status-light {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  vertical-align: middle;
}

.status-light--on {
  background: var(--success);
  box-shadow: 0 0 0 3px rgba(5, 150, 105, 0.22);
}

.status-light--off {
  background: var(--danger);
  box-shadow: 0 0 0 3px rgba(220, 38, 38, 0.22);
}

.dialog-tip {
  margin: 0;
  font-size: 12.5px;
  color: var(--text-tertiary);
}
</style>
