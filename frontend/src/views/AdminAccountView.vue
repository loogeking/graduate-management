<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ApiError } from '../api/client'
import { deleteAdmin, listAdmins } from '../api/adminUser'

const router = useRouter()

const admins = ref([])
const loading = ref(true)
const busy = ref(false)
const includeDisabled = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    admins.value = await listAdmins({ includeDisabled: includeDisabled.value })
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '管理员列表加载失败。'
  } finally {
    loading.value = false
  }
}

function createAdmin() {
  router.push({ name: 'admin-create' })
}

function editAdmin(admin) {
  router.push({ name: 'admin-edit', params: { id: admin.id } })
}

async function removeAdmin(admin) {
  const confirmed = window.confirm(
    `确定删除管理员「${admin.loginNo}」吗？该账号将无法登录，如果它创建过导入批次，系统会拒绝删除。`,
  )
  if (!confirmed) {
    return
  }
  busy.value = true
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await deleteAdmin(admin.id)
    successMessage.value = `管理员「${admin.loginNo}」已删除。`
    await load()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '删除管理员失败。'
  } finally {
    busy.value = false
  }
}

function onToggleDisabled() {
  load()
}

onMounted(load)
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">ACCESS MANAGEMENT</p>
        <h1>管理员账号</h1>
      </div>
      <div class="heading-actions">
        <button class="button button-quiet" type="button" :disabled="loading" @click="load">
          {{ loading ? '正在加载' : '刷新' }}
        </button>
        <button class="button button-primary" type="button" @click="createAdmin">新增管理员</button>
      </div>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage" class="notice notice-success" role="status">{{ successMessage }}</p>

    <section class="form-panel">
      <div class="section-title">
        <h2>学院管理员</h2>
        <label class="deleted-toggle">
          <input v-model="includeDisabled" type="checkbox" @change="onToggleDisabled">
          <span>显示已停用</span>
        </label>
      </div>

      <table v-if="admins.length" class="admin-table">
        <thead>
          <tr>
            <th>管理员编号</th><th>负责学院</th><th>状态</th><th>创建时间</th><th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="admin in admins" :key="admin.id" :class="{ 'row-disabled': !admin.enabled }">
            <td>{{ admin.loginNo }}</td>
            <td>{{ admin.collegeName || '—' }}</td>
            <td>
              <span class="state-pill" :class="admin.enabled ? 'state-enabled' : 'state-disabled'">
                {{ admin.enabled ? '启用' : '停用' }}
              </span>
            </td>
            <td>{{ (admin.createdAt || '').replace('T', ' ').slice(0, 16) }}</td>
            <td class="row-actions">
              <button class="text-button" type="button" :disabled="busy" @click="editAdmin(admin)">编辑</button>
              <button class="text-button" type="button" :disabled="busy" @click="removeAdmin(admin)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else-if="loading" class="empty-state">正在加载管理员…</p>
      <p v-else class="empty-state">还没有学院管理员，点击右上角「新增管理员」创建。</p>

      <p class="muted-copy admin-tip">
        超级管理员账号不在本列表中维护；学院管理员只能维护本学院数据，账号本身由超级管理员统一管理。
      </p>
    </section>
  </main>
</template>

<style scoped>
.heading-actions {
  display: flex;
  gap: 10px;
}

.deleted-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #5f6a61;
  font-size: 12px;
  font-weight: 400;
}

.admin-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.admin-table th,
.admin-table td {
  padding: 10px;
  border-bottom: 1px solid #edf0ea;
  text-align: left;
  white-space: nowrap;
}

.admin-table th {
  color: #6f7a71;
  font-size: 12px;
  font-weight: 600;
}

.row-disabled {
  color: #98a099;
}

.row-actions {
  display: flex;
  gap: 6px;
}

.admin-tip {
  margin-top: 16px;
  font-size: 12px;
}

@media (max-width: 700px) {
  .admin-table {
    display: block;
    overflow-x: auto;
  }
}
</style>