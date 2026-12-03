<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

// 用户列表数据（后续可替换为接口返回）
const tableData = ref([
  { id: 1, name: 'Tom', phone: '13800138000', address: '上海市浦东新区世纪大道 100 号', date: '2016-05-03' },
  { id: 2, name: 'Jerry', phone: '13900139000', address: '北京市海淀区中关村大街 1 号', date: '2016-05-02' },
  { id: 3, name: 'Lucy', phone: '13700137000', address: '广州市天河区体育西路 8 号', date: '2016-05-04' },
  { id: 4, name: 'Mike', phone: '13600136000', address: '杭州市西湖区文三路 66 号', date: '2016-05-01' },
])

// 搜索框绑定值与已生效的查询关键字
const input2 = ref('')
const keyword = ref('')

const filteredData = computed(() => {
  const key = keyword.value.trim()
  if (!key) return tableData.value
  return tableData.value.filter(
    (item) => item.name.includes(key) || item.phone.includes(key),
  )
})

const handleSearch = () => {
  keyword.value = input2.value
}

// 弹窗表单
const dialogVisible = ref(false)
const dialogTitle = ref('添加用户')
const formRef = ref()
const form = reactive({
  id: null,
  name: '',
  phone: '',
  address: '',
  date: '',
})

const rules = {
  name: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' },
  ],
}

const resetForm = () => {
  form.id = null
  form.name = ''
  form.phone = ''
  form.address = ''
  form.date = ''
  formRef.value?.clearValidate()
}

const today = () => {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

const handleAdd = () => {
  dialogTitle.value = '添加用户'
  resetForm()
  dialogVisible.value = true
}

const handleEdit = (row) => {
  dialogTitle.value = '编辑用户'
  resetForm()
  Object.assign(form, {
    id: row.id,
    name: row.name,
    phone: row.phone,
    address: row.address,
    date: row.date,
  })
  dialogVisible.value = true
}

const handleDelete = (row) => {
  ElMessageBox.confirm(`确定删除用户「${row.name}」吗？`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning',
  })
    .then(() => {
      tableData.value = tableData.value.filter((item) => item.id !== row.id)
      ElMessage.success('删除成功')
    })
    .catch(() => {})
}

const handleSubmit = () => {
  formRef.value.validate((valid) => {
    if (!valid) return
    if (form.id === null) {
      const maxId = tableData.value.reduce((m, item) => Math.max(m, item.id), 0)
      tableData.value.unshift({
        id: maxId + 1,
        name: form.name,
        phone: form.phone,
        address: form.address,
        date: today(),
      })
      ElMessage.success('添加成功')
    } else {
      const target = tableData.value.find((item) => item.id === form.id)
      if (target) {
        Object.assign(target, {
          name: form.name,
          phone: form.phone,
          address: form.address,
        })
      }
      ElMessage.success('保存成功')
    }
    dialogVisible.value = false
  }).catch(() => {})
}
</script>

<template>
  <el-card shadow="never" class="page-card">
    <div class="toolbar">
      <el-input
        v-model="input2"
        style="max-width: 600px; margin-right: 20px"
        placeholder="请输入用户名或手机号"
        clearable
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      >
        <template #append>
          <el-button icon="Search" @click="handleSearch" />
        </template>
      </el-input>
      <el-button type="primary" @click="handleAdd">添加用户</el-button>
    </div>

    <el-table :data="filteredData" border style="width: 100%; margin-top: 20px" align="center">
      <el-table-column type="index" label="序号" width="80" align="center" />
      <el-table-column prop="name" label="用户名" width="180" align="center" />
      <el-table-column prop="phone" label="手机号" width="160" align="center" />
      <el-table-column prop="address" label="住址" align="center" show-overflow-tooltip />
      <el-table-column prop="date" label="创建时间" width="140" align="center" />
      <el-table-column label="操作" width="160" align="center">
        <template #default="scope">
          <el-button
            type="primary"
            circle
            icon="Edit"
            @click="handleEdit(scope.row)"
          />
          <el-button
            circle
            type="danger"
            icon="Delete"
            @click="handleDelete(scope.row)"
          />
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="用户名" prop="name">
          <el-input v-model="form.name" placeholder="请输入用户名" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" placeholder="请输入 11 位手机号" />
        </el-form-item>
        <el-form-item label="住址" prop="address">
          <el-input v-model="form.address" type="textarea" :rows="2" placeholder="请输入住址" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
</style>
