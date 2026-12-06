<template>
  <div class="app-shell">
    <header class="app-header">
      <RouterLink class="brand" :to="currentUser ? '/' : '/login'">毕业生信息管理系统</RouterLink>
      <nav v-if="currentUser" class="main-nav" aria-label="主导航">
        <RouterLink to="/">运行状态</RouterLink>
        <RouterLink v-if="isAdmin" to="/catalog">学院与专业</RouterLink>
        <RouterLink v-if="isAdmin" to="/students">学生档案</RouterLink>
        <RouterLink v-if="isAdmin" to="/admin/destination-submissions">去向审核</RouterLink>
        <RouterLink v-if="isAdmin" to="/admin/graduate-records">全校查询</RouterLink>
        <RouterLink v-if="isAdmin" to="/admin/statistics">分类统计</RouterLink>
        <RouterLink v-if="isSuperAdmin" to="/students/import">名册导入</RouterLink>
        <RouterLink v-if="isSuperAdmin" to="/admin/accounts">管理员账号</RouterLink>
        <RouterLink v-if="isStudent" to="/me/profile">我的档案</RouterLink>
        <RouterLink v-if="isStudent" to="/alumni">校友圈</RouterLink>
        <RouterLink v-if="isStudent && destinationEligible" to="/me/destination">我的去向</RouterLink>
      </nav>
      <div v-if="currentUser" class="account-menu">
        <span>{{ currentUser.loginNo }} · {{ roleLabel }}</span>
        <button class="button button-quiet" type="button" :disabled="signingOut" @click="signOut">
          {{ signingOut ? '正在退出' : '退出登录' }}
        </button>
      </div>
    </header>
    <RouterView />
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { logout } from './api/client'
import {
  destinationEligible,
  refreshDestinationEligibility,
  resetDestinationEligibility,
} from './auth/destinationAccess'
import { clearCurrentUser, currentUser } from './auth/session'

const router = useRouter()
const signingOut = ref(false)
const isAdmin = computed(() => ['ADMIN', 'SUPER_ADMIN'].includes(currentUser.value?.role))
const isSuperAdmin = computed(() => currentUser.value?.role === 'SUPER_ADMIN')
const isStudent = computed(() => currentUser.value?.role === 'STUDENT')
const roleLabel = computed(() => ({
  STUDENT: '学生',
  ADMIN: '学院管理员',
  SUPER_ADMIN: '超级管理员',
}[currentUser.value?.role] || '用户'))

watch(currentUser, async (user) => {
  if (user?.role === 'STUDENT') {
    await refreshDestinationEligibility()
  } else {
    resetDestinationEligibility()
  }
}, { immediate: true })

async function signOut() {
  signingOut.value = true
  try {
    await logout()
  } catch {
    // The server session may already have expired.
  } finally {
    clearCurrentUser()
    resetDestinationEligibility()
    signingOut.value = false
    await router.push({ name: 'login' })
  }
}
</script>
