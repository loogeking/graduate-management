<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, login } from '../api/client'
import { refreshCurrentUser } from '../auth/session'
import AppIcon from '../components/AppIcon.vue'

const route = useRoute()
const router = useRouter()
const loginNo = ref('')
const password = ref('')
const showPassword = ref(false)
const submitting = ref(false)
const errorMessage = ref('')
const passwordInput = ref(null)

const demoAccounts = [
  {
    loginNo: 'demo_super',
    password: 'Demo@2026',
    role: '超级管理员',
    detail: '全校档案、审核、统计与账号维护',
    icon: 'settings',
  },
  {
    loginNo: 'demo_admin',
    password: 'Demo@2026',
    role: '学院管理员',
    detail: '信息与软件工程学院',
    icon: 'building',
  },
  {
    loginNo: '2021001010101',
    password: 'Campus@1010101',
    role: '学生',
    detail: '孙婧 · 2021 级软件工程',
    icon: 'graduation',
  },
]

function fillDemo(account) {
  loginNo.value = account.loginNo
  password.value = account.password
  errorMessage.value = ''
  passwordInput.value?.focus()
}

async function submitLogin() {
  if (submitting.value) {
    return
  }
  submitting.value = true
  errorMessage.value = ''
  try {
    await login({ loginNo: loginNo.value.trim(), password: password.value })
    await refreshCurrentUser()
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    const target = redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/'
    await router.replace(target)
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
  <div class="login-shell">
    <main class="login-page">
      <div class="login-layout">
        <section class="login-intro" aria-label="系统介绍">
          <RouterLink class="login-brand" to="/login">
            <span class="brand-mark"><AppIcon name="graduation" :size="26" /></span>
            <span class="brand-text">
              <strong>毕业生信息管理系统</strong>
              <small>GRADUATE MANAGEMENT</small>
            </span>
          </RouterLink>

          <p class="eyebrow">CAMPUS · GRADUATION · FUTURE</p>
          <h1>把每一次毕业，<br />都记录成<em>新的出发</em>。</h1>
          <p>
            从学生档案、毕业去向采集与审核，到全校分类统计和校友圈，
            一个系统串起毕业生离校前后的完整信息流。
          </p>

          <div class="login-features" aria-label="核心能力">
            <span class="login-feature">学生档案</span>
            <span class="login-feature">去向审核</span>
            <span class="login-feature">分类统计</span>
            <span class="login-feature">校友圈</span>
          </div>
        </section>

        <section class="login-card" aria-labelledby="login-title">
          <div class="login-card-head">
            <p class="eyebrow">WELCOME BACK</p>
            <h2 id="login-title">登录系统</h2>
            <p>使用管理员编号或学号登录，继续处理毕业季事务。</p>
          </div>

          <form class="form-stack" @submit.prevent="submitLogin">
            <label class="field">
              <span>登录编号</span>
              <input
                v-model="loginNo"
                autocomplete="username"
                maxlength="64"
                required
                autofocus
                spellcheck="false"
                placeholder="管理员编号或 13 位学号"
              >
            </label>

            <label class="field">
              <span>密码</span>
              <span class="password-wrap">
                <input
                  ref="passwordInput"
                  v-model="password"
                  :type="showPassword ? 'text' : 'password'"
                  autocomplete="current-password"
                  maxlength="128"
                  required
                  placeholder="请输入登录密码"
                >
                <button
                  class="password-toggle"
                  type="button"
                  :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                  :title="showPassword ? '隐藏密码' : '显示密码'"
                  @click="showPassword = !showPassword"
                >
                  <AppIcon :name="showPassword ? 'eyeOff' : 'eye'" :size="17" />
                </button>
              </span>
            </label>

            <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>

            <button class="button button-primary login-submit" type="submit" :disabled="submitting">
              <AppIcon v-if="!submitting" name="arrow" :size="17" />
              {{ submitting ? '正在登录…' : '进入系统' }}
            </button>
          </form>

          <div class="demo-accounts">
            <div class="demo-accounts-title">
              演示账号
              <span>点击自动填入，不会直接登录</span>
            </div>
            <div class="demo-list">
              <button
                v-for="account in demoAccounts"
                :key="account.loginNo"
                class="demo-account"
                type="button"
                @click="fillDemo(account)"
              >
                <span class="demo-account-icon"><AppIcon :name="account.icon" :size="15" /></span>
                <span class="demo-account-copy">
                  <strong>{{ account.role }} · {{ account.loginNo }}</strong>
                  <small>{{ account.detail }}</small>
                </span>
                <span class="demo-account-arrow">›</span>
              </button>
            </div>
          </div>

          <p class="login-card-foot">
            演示环境中的学生与去向数据均为虚构，仅用于课程展示。
          </p>
        </section>
      </div>
    </main>
  </div>
</template>
