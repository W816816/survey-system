<script setup>
// FR-01 / DM-01：注册、登录；密码规则见方案 §4.6（长度 8~32，无复杂度要求）。
// 前端校验只是体验，服务端仍全量校验（含账号唯一、锁定、禁用）。
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import * as auth from '@/api/auth'
import { login } from '@/stores/session'
import { PASSWORD_MAX, PASSWORD_MIN, USERNAME_MAX, USERNAME_MIN } from '@/constants'

const route = useRoute()
const router = useRouter()
const mode = ref('login')
const loading = ref(false)
const formRef = ref(null)

const form = reactive({
  username: '',
  password: '',
  password2: '',
})

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: USERNAME_MIN, max: USERNAME_MAX, message: `用户名需 ${USERNAME_MIN}~${USERNAME_MAX} 个字符（BR-01）`, trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: PASSWORD_MIN, max: PASSWORD_MAX, message: `密码长度需 ${PASSWORD_MIN}~${PASSWORD_MAX} 位`, trigger: 'blur' },
  ],
  password2: [
    {
      validator: (rule, value, callback) => {
        if (mode.value === 'register' && value !== form.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur',
    },
  ],
}

function switchMode(next) {
  mode.value = next
  formRef.value?.clearValidate()
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    if (mode.value === 'register') {
      await auth.register({ username: form.username, password: form.password })
      ElMessage.success('注册成功，请登录')
      mode.value = 'login'
      form.password2 = ''
      return
    }
    await login({ username: form.username, password: form.password })
    ElMessage.success('登录成功')
    const redirect = route.query.redirect
    await router.replace(typeof redirect === 'string' && redirect.startsWith('/') ? redirect : '/')
  } catch (error) {
    ElMessage.error(error.message || '操作失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <el-card class="login-card">
      <h2 class="title">在线问卷平台</h2>
      <el-radio-group v-model="mode" class="switch" @change="switchMode(mode)">
        <el-radio-button value="login">登录</el-radio-button>
        <el-radio-button value="register">注册</el-radio-button>
      </el-radio-group>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submit">
        <el-form-item label="用户名" prop="username">
          <el-input v-model.trim="form.username" :maxlength="USERNAME_MAX" placeholder="3~50 位" clearable />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" :maxlength="PASSWORD_MAX" show-password :placeholder="`长度 ${PASSWORD_MIN}~${PASSWORD_MAX} 位`" />
        </el-form-item>
        <el-form-item v-if="mode === 'register'" label="确认密码" prop="password2">
          <el-input v-model="form.password2" type="password" :maxlength="PASSWORD_MAX" show-password placeholder="再次输入密码" />
        </el-form-item>
        <el-button type="primary" class="submit" :loading="loading" @click="submit">
          {{ mode === 'login' ? '登录' : '注册' }}
        </el-button>
      </el-form>
      <p class="tip">连续 5 次登录失败会锁定该账号 10 分钟（方案 §4.6）。</p>
    </el-card>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f5f7fa;
}

.login-card {
  width: 380px;
}

.title {
  margin: 0 0 16px;
  text-align: center;
  font-size: 20px;
}

.switch {
  display: flex;
  justify-content: center;
  margin-bottom: 16px;
}

.submit {
  width: 100%;
}

.tip {
  margin: 12px 0 0;
  font-size: 12px;
  color: #909399;
}
</style>
