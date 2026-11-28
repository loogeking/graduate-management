<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, login } from '../api/client'
import { refreshCurrentUser } from '../auth/session'

const route = useRoute()
const router = useRouter()
const loginNo = ref('')
const password = ref('')
const submitting = ref(false)
const errorMessage = ref('')

async function submitLogin() {
  submitting.value = true
  errorMessage.value = ''

  try {
    await login({ loginNo: loginNo.value.trim(), password: password.value })
    await refreshCurrentUser()
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    await router.replace(redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/')
  } catch (error) {
    errorMessage.value = error instanceof ApiError
      ? error.message
      : '登录失败，请稍后重试。'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <main class="login-page">
    <section class="login-panel" aria-labelledby="login-title">
      <p class="eyebrow">GRADUATE MANAGEMENT</p>
      <h1 id="login-title">登录系统</h1>
      <p class="muted-copy">使用管理员编号或学号登录。</p>

      <form class="form-stack" @submit.prevent="submitLogin">
        <label class="field">
          <span>登录编号</span>
          <input v-model="loginNo" autocomplete="username" maxlength="64" required autofocus>
        </label>
        <label class="field">
          <span>密码</span>
          <input v-model="password" autocomplete="current-password" maxlength="128" required type="password">
        </label>
        <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
        <button class="button button-primary button-wide" type="submit" :disabled="submitting">
          {{ submitting ? '正在登录' : '登录' }}
        </button>
      </form>
    </section>
  </main>
</template>
