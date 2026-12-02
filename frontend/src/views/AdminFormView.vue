<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '../api/client'
import { listColleges } from '../api/catalog'
import { createAdmin, getAdmin, updateAdmin } from '../api/adminUser'

const route = useRoute()
const router = useRouter()

const adminId = ref(route.params.id ? Number(route.params.id) : null)
const isEditing = computed(() => adminId.value !== null)

const colleges = ref([])
const loading = ref(true)
const submitting = ref(false)
const errorMessage = ref('')

const form = reactive({
  loginNo: '',
  password: '',
  collegeId: '',
  enabled: true,
})

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    colleges.value = await listColleges()

    if (isEditing.value) {
      const admin = await getAdmin(adminId.value)
      Object.assign(form, {
        loginNo: admin.loginNo,
        collegeId: admin.collegeId ? String(admin.collegeId) : '',
        enabled: admin.enabled,
      })
      return
    }

    const firstEnabled = colleges.value[0]
    if (firstEnabled) {
      form.collegeId = String(firstEnabled.id)
    }
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '数据加载失败。'
  } finally {
    loading.value = false
  }
}

function validate() {
  if (!form.loginNo.trim()) {
    return '管理员编号不能为空'
  }
  if (form.loginNo.trim().length > 64) {
    return '管理员编号不能超过 64 个字符'
  }
  if (!form.collegeId) {
    return '请选择负责学院'
  }
  if (!isEditing.value) {
    if (!form.password) {
      return '请设置初始密码'
    }
    if (form.password.length < 8 || form.password.length > 128) {
      return '初始密码需要 8 至 128 个字符'
    }
  } else if (form.password && (form.password.length < 8 || form.password.length > 128)) {
    return '重置密码需要 8 至 128 个字符，留空表示不修改'
  }
  return null
}

async function submit() {
  const issue = validate()
  if (issue) {
    errorMessage.value = issue
    return
  }

  submitting.value = true
  errorMessage.value = ''
  try {
    if (isEditing.value) {
      const payload = {
        collegeId: Number(form.collegeId),
        enabled: form.enabled,
      }
      if (form.password) {
        payload.password = form.password
      }
      await updateAdmin(adminId.value, payload)
    } else {
      await createAdmin({
        loginNo: form.loginNo.trim(),
        password: form.password,
        collegeId: Number(form.collegeId),
      })
    }
    await router.push({ name: 'admin-accounts' })
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '保存失败，请稍后重试。'
  } finally {
    submitting.value = false
  }
}

function cancel() {
  router.push({ name: 'admin-accounts' })
}

onMounted(load)
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">ACCESS MANAGEMENT</p>
        <h1>{{ isEditing ? '编辑学院管理员' : '新增学院管理员' }}</h1>
      </div>
      <button class="button button-quiet" type="button" @click="cancel">返回管理员列表</button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>

    <section class="form-panel">
      <p v-if="loading" class="empty-state">正在加载…</p>

      <template v-else>
        <div class="admin-form">
          <label class="field">
            <span>管理员编号</span>
            <input v-model="form.loginNo" :disabled="isEditing" maxlength="64" autocomplete="off">
            <small>{{ isEditing ? '管理员编号不可修改' : '登录使用，创建后不可修改' }}</small>
          </label>

          <label class="field">
            <span>负责学院</span>
            <select v-model="form.collegeId">
              <option value="">请选择学院</option>
              <option v-for="college in colleges" :key="college.id" :value="String(college.id)">
                {{ college.collegeName }}
              </option>
            </select>
            <small>学院管理员只能维护该学院的档案</small>
          </label>

          <label class="field">
            <span>{{ isEditing ? '重置密码（留空不修改）' : '初始密码' }}</span>
            <input
              v-model="form.password"
              :autocomplete="isEditing ? 'new-password' : 'new-password'"
              maxlength="128"
              :minlength="8"
              :required="!isEditing"
              type="password"
            >
            <small>8 至 128 个字符</small>
          </label>

          <label v-if="isEditing" class="field">
            <span>状态</span>
            <select v-model="form.enabled">
              <option :value="true">启用</option>
              <option :value="false">停用</option>
            </select>
            <small>停用后该账号无法登录，已登录的会话会在下次请求时被拒绝</small>
          </label>
        </div>

        <div class="form-actions">
          <button class="button button-primary" type="button" :disabled="submitting" @click="submit">
            {{ submitting ? '正在保存' : (isEditing ? '保存修改' : '创建管理员') }}
          </button>
          <button class="button" type="button" :disabled="submitting" @click="cancel">取消</button>
        </div>
      </template>
    </section>
  </main>
</template>

<style scoped>
.admin-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-items: start;
  gap: 18px 20px;
}

.admin-form .field {
  align-content: start;
}

.form-actions {
  display: flex;
  gap: 12px;
  margin-top: 26px;
  padding-top: 20px;
  border-top: 1px solid #edf0ea;
}

@media (max-width: 700px) {
  .admin-form {
    grid-template-columns: 1fr;
  }
}
</style>