<script setup>
import { onMounted, ref } from 'vue'
import { ApiError, createAdminUser, getColleges } from '../api/client'

const colleges = ref([])
const loadingColleges = ref(true)
const submitting = ref(false)
const loginNo = ref('')
const password = ref('')
const collegeId = ref('')
const errorMessage = ref('')
const successMessage = ref('')

async function loadColleges() {
  loadingColleges.value = true
  try {
    colleges.value = await getColleges()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '学院列表加载失败。'
  } finally {
    loadingColleges.value = false
  }
}

async function submitAccount() {
  submitting.value = true
  errorMessage.value = ''
  successMessage.value = ''

  try {
    const account = await createAdminUser({
      loginNo: loginNo.value.trim(),
      password: password.value,
      collegeId: Number(collegeId.value),
    })
    successMessage.value = `管理员 ${account.loginNo} 已创建。`
    loginNo.value = ''
    password.value = ''
    collegeId.value = ''
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '创建账号失败，请重试。'
  } finally {
    submitting.value = false
  }
}

onMounted(loadColleges)
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">ACCESS MANAGEMENT</p>
        <h1>创建学院管理员</h1>
      </div>
    </section>

    <section class="form-panel">
      <p class="muted-copy">新账号会绑定到所选学院，并立即启用。</p>
      <form class="form-stack form-narrow" @submit.prevent="submitAccount">
        <label class="field">
          <span>管理员编号</span>
          <input v-model="loginNo" autocomplete="off" maxlength="64" required>
        </label>
        <label class="field">
          <span>初始密码</span>
          <input v-model="password" autocomplete="new-password" minlength="8" maxlength="128" required type="password">
          <small>至少 8 个字符</small>
        </label>
        <label class="field">
          <span>负责学院</span>
          <select v-model="collegeId" :disabled="loadingColleges || colleges.length === 0" required>
            <option value="" disabled>{{ loadingColleges ? '正在加载学院' : '请选择学院' }}</option>
            <option v-for="college in colleges" :key="college.id" :value="String(college.id)">
              {{ college.collegeName }}
            </option>
          </select>
        </label>
        <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
        <p v-if="successMessage" class="notice notice-success" role="status">{{ successMessage }}</p>
        <button class="button button-primary" type="submit" :disabled="submitting || loadingColleges || colleges.length === 0">
          {{ submitting ? '正在创建' : '创建管理员' }}
        </button>
      </form>
    </section>
  </main>
</template>
