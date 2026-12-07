<script setup>
// 管理员用户管理（FR-17、DM-16、方案 §6.2 / §9 第 7 步）：
// 支持用户列表分页与筛选、新增用户、启用/禁用、重置密码、授予/收回 can_publish。
// 全程使用 Element Plus 与 Vue 模板转义（绝不使用 v-html，DM-19）；绝不回显或展示密码（BR-02）。
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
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
import { session } from '@/stores/session'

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

// 防止同一行并发点击开关
const pendingPublishId = ref(null)
const pendingStatusId = ref(null)

// 新增用户弹窗
const createVisible = ref(false)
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

// 重置密码弹窗
const resetVisible = ref(false)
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

function openCreate() {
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
    ElMessage.success('用户已创建')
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
    ElMessage.success(nextVal ? `已授予「${row.username}」发布权` : `已收回「${row.username}」发布权`)
  } catch (error) {
    row.canPublish = previous
    ElMessage.error(error.message || '更新发布权失败')
  } finally {
    pendingPublishId.value = null
  }
}

function openResetPassword(row) {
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

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <div class="head">
      <h2 class="title">用户管理</h2>
      <el-button type="primary" @click="openCreate">新增用户</el-button>
    </div>
    <p class="sub">
      管理平台账号、启用/禁用状态、重置密码及发布权限（FR-17、DM-16）。授予发布权的普通用户可通过「我的问卷」入口管理自己创建的问卷（§4.1）。
    </p>

    <el-form class="filters" inline @submit.prevent="search">
      <el-form-item label="用户名">
        <el-input
          v-model="filters.keyword"
          placeholder="搜索用户名"
          clearable
          style="width: 200px"
          @keyup.enter="search"
          @clear="search"
        />
      </el-form-item>
      <el-form-item label="角色">
        <el-select v-model="filters.role" placeholder="全部" clearable style="width: 120px" @change="search">
          <el-option label="全部" value="" />
          <el-option label="管理员 (ADMIN)" :value="ROLE_ADMIN" />
          <el-option label="普通用户 (USER)" :value="ROLE_USER" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="filters.status" placeholder="全部" clearable style="width: 110px" @change="search">
          <el-option label="全部" value="" />
          <el-option label="启用" :value="1" />
          <el-option label="禁用" :value="0" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" plain @click="search">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table :data="rows" border stripe>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="username" label="用户名" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">
          <span>{{ row.username }}</span>
          <el-tag v-if="isSelf(row)" size="small" type="info" effect="plain" class="self-tag">当前</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="角色" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="row.role === ROLE_ADMIN ? 'danger' : 'info'" size="small">
            {{ row.role === ROLE_ADMIN ? '管理员' : '普通用户' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="发布权 (can_publish)" width="170" align="center">
        <template #default="{ row }">
          <el-switch
            :model-value="row.canPublish"
            :loading="pendingPublishId === row.id"
            inline-prompt
            active-text="可发布"
            inactive-text="关闭"
            @change="(val) => onToggleCanPublish(row, val)"
          />
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
            {{ row.status === 1 ? '启用' : '禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openResetPassword(row)">重置密码</el-button>
          <el-button
            link
            :type="row.status === 1 ? 'danger' : 'success'"
            :loading="pendingStatusId === row.id"
            :disabled="row.status === 1 && isSelf(row)"
            @click="onToggleStatus(row)"
          >
            {{ row.status === 1 ? '禁用' : '启用' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      layout="total, sizes, prev, pager, next"
      :total="total"
      :page-size="size"
      :current-page="page"
      :page-sizes="[10, 20, 50]"
      @current-change="onPage"
      @size-change="onSizeChange"
    />

    <el-dialog v-model="createVisible" title="新增用户" width="460px" destroy-on-close>
      <el-form
        ref="createFormRef"
        :model="createForm"
        :rules="createRules"
        label-width="88px"
        autocomplete="off"
        @submit.prevent="onCreate"
      >
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model.trim="createForm.username"
            name="new-user-username"
            autocomplete="off"
            :maxlength="USERNAME_MAX"
            placeholder="3~50 位唯一用户名"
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
            :placeholder="`长度 ${PASSWORD_MIN}~${PASSWORD_MAX} 位`"
          />
        </el-form-item>
        <el-form-item label="角色" prop="role">
          <el-radio-group v-model="createForm.role">
            <el-radio :value="ROLE_USER">普通用户 (USER)</el-radio>
            <el-radio :value="ROLE_ADMIN">管理员 (ADMIN)</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="发布权">
          <el-switch v-model="createForm.canPublish" active-text="授予发布权" inactive-text="默认关闭" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="onCreate">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="resetVisible"
      :title="`重置密码：${resetTarget ? resetTarget.username : ''}`"
      width="440px"
      destroy-on-close
    >
      <el-form
        ref="resetFormRef"
        :model="resetForm"
        :rules="resetRules"
        label-width="88px"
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
            :placeholder="`长度 ${PASSWORD_MIN}~${PASSWORD_MAX} 位`"
          />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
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
      <p class="dialog-tip">新密码将使用 BCrypt 加密保存，系统不会回显原密码或新密码（BR-02、§4.6）。</p>
      <template #footer>
        <el-button @click="resetVisible = false">取消</el-button>
        <el-button type="primary" :loading="resetting" @click="onResetPassword">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.title {
  margin: 0;
  font-size: 18px;
}

.sub {
  margin: 8px 0 12px;
  color: #909399;
  font-size: 13px;
}

.filters {
  margin-bottom: 4px;
}

.self-tag {
  margin-left: 6px;
}

.pager {
  justify-content: flex-end;
  margin-top: 12px;
}

.dialog-tip {
  margin: 0;
  font-size: 12px;
  color: #909399;
}
</style>
