<template>
  <div class="app-shell">
    <header v-if="currentUser" ref="headerRef" class="app-header">
      <div class="app-header-inner">
        <RouterLink class="brand" to="/" @click="closeMenus">
          <span class="brand-mark"><AppIcon name="graduation" :size="25" /></span>
          <span class="brand-text">
            <strong>毕业生信息管理</strong>
            <small>GRADUATE MANAGEMENT</small>
          </span>
        </RouterLink>

        <nav class="main-nav" :class="{ 'is-open': menuOpen }" aria-label="主导航">
          <RouterLink
            v-for="item in navItems"
            :key="item.path"
            :to="item.path"
            :class="{ 'is-active': isItemActive(item) }"
            @click="closeMenus"
          >
            <AppIcon :name="item.icon" :size="15" />
            <span>{{ item.label }}</span>
          </RouterLink>

          <details v-if="moreItems.length" ref="moreDetails" class="nav-more">
            <summary>
              <AppIcon name="database" :size="15" />
              <span>更多</span>
            </summary>
            <div class="nav-more-panel">
              <RouterLink
                v-for="item in moreItems"
                :key="item.path"
                :to="item.path"
                :class="{ 'is-active': isItemActive(item) }"
                @click="closeMenus"
              >
                <AppIcon :name="item.icon" :size="16" />
                <span>{{ item.label }}</span>
              </RouterLink>
            </div>
          </details>

          <div class="nav-mobile-footer">
            <span class="nav-mobile-user">{{ currentUser.loginNo }} · {{ roleLabel }}</span>
            <button class="user-popover-link signout-action" type="button" @click="signOut">
              <AppIcon name="logout" :size="16" />
              {{ signingOut ? '正在退出…' : '退出登录' }}
            </button>
          </div>
        </nav>

        <div class="account-menu">
          <button
            class="user-chip"
            type="button"
            :aria-expanded="userOpen"
            aria-haspopup="menu"
            @click="toggleUserMenu"
          >
            <span class="user-avatar">{{ userInitial }}</span>
            <span class="user-meta">
              <strong>{{ currentUser.loginNo }}</strong>
              <small>{{ roleLabel }}</small>
            </span>
            <AppIcon name="chevron" :size="13" />
          </button>

          <div v-if="userOpen" class="user-popover" role="menu">
            <div class="user-popover-head">
              <strong>{{ currentUser.loginNo }}</strong>
              <span>{{ roleLabel }} · 已登录</span>
            </div>
            <RouterLink v-if="isStudent" to="/me/profile" @click="closeMenus">
              <AppIcon name="profile" :size="16" />我的档案
            </RouterLink>
            <RouterLink v-if="isStudent" to="/alumni" @click="closeMenus">
              <AppIcon name="alumni" :size="16" />校友圈
            </RouterLink>
            <RouterLink v-if="isAdmin" to="/admin/statistics" @click="closeMenus">
              <AppIcon name="chart" :size="16" />分类统计
            </RouterLink>
            <button class="signout-action" type="button" :disabled="signingOut" @click="signOut">
              <AppIcon name="logout" :size="16" />
              {{ signingOut ? '正在退出…' : '退出登录' }}
            </button>
          </div>
        </div>

        <button
          class="nav-toggle"
          type="button"
          :aria-expanded="menuOpen"
          aria-label="切换导航菜单"
          @click="toggleMobileMenu"
        >
          <AppIcon :name="menuOpen ? 'close' : 'menu'" :size="20" />
        </button>
      </div>
    </header>

    <main class="app-main">
      <RouterView />
    </main>

    <footer v-if="currentUser" class="app-footer">
      <div class="footer-inner">
        <div class="footer-brand">
          <span class="brand-mark"><AppIcon name="graduation" :size="22" /></span>
          <div>
            <strong>毕业生信息管理系统</strong>
            <p>面向学院管理员的毕业去向采集、审核、统计与校友联络平台。演示数据均为虚构。</p>
          </div>
        </div>
        <div class="footer-group">
          <h3>快速入口</h3>
          <RouterLink to="/">工作台</RouterLink>
          <RouterLink v-if="isAdmin" to="/students">学生档案</RouterLink>
          <RouterLink v-if="isAdmin" to="/admin/destination-submissions">去向审核</RouterLink>
          <RouterLink v-if="isStudent" to="/me/destination">我的去向</RouterLink>
          <RouterLink v-if="isStudent" to="/alumni">校友圈</RouterLink>
        </div>
        <div class="footer-group">
          <h3>系统状态</h3>
          <span class="footer-status"><span class="status-dot status-success" aria-hidden="true"></span>服务运行中</span>
          <span>数据仅用于课程演示</span>
          <span>版本 1.0 · {{ currentYear }}</span>
        </div>
      </div>
      <div class="footer-bottom">© {{ currentYear }} 毕业生信息管理系统 · 校园毕业季</div>
    </footer>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from './components/AppIcon.vue'
import { logout } from './api/client'
import {
  destinationEligible,
  refreshDestinationEligibility,
  resetDestinationEligibility,
} from './auth/destinationAccess'
import { clearCurrentUser, currentUser } from './auth/session'

const route = useRoute()
const router = useRouter()
const signingOut = ref(false)
const menuOpen = ref(false)
const userOpen = ref(false)
const headerRef = ref(null)
const moreDetails = ref(null)

const isAdmin = computed(() => ['ADMIN', 'SUPER_ADMIN'].includes(currentUser.value?.role))
const isSuperAdmin = computed(() => currentUser.value?.role === 'SUPER_ADMIN')
const isStudent = computed(() => currentUser.value?.role === 'STUDENT')
const roleLabel = computed(() => ({
  STUDENT: '学生',
  ADMIN: '学院管理员',
  SUPER_ADMIN: '超级管理员',
}[currentUser.value?.role] || '用户'))
const userInitial = computed(() => (currentUser.value?.role === 'STUDENT' ? '学' : '管'))
const currentYear = new Date().getFullYear()

const navItems = computed(() => {
  if (isSuperAdmin.value) {
    return [
      { path: '/', label: '工作台', icon: 'home', names: ['home'] },
      { path: '/students', label: '学生档案', icon: 'users', names: ['students', 'student-create', 'student-edit', 'student-view', 'student-destination'] },
      { path: '/admin/destination-submissions', label: '去向审核', icon: 'clipboard', names: ['destination-review'] },
      { path: '/admin/graduate-records', label: '全校查询', icon: 'chart', names: ['graduate-records'] },
      { path: '/admin/statistics', label: '分类统计', icon: 'trending', names: ['destination-statistics'] },
    ]
  }
  if (isAdmin.value) {
    return [
      { path: '/', label: '工作台', icon: 'home', names: ['home'] },
      { path: '/students', label: '学生档案', icon: 'users', names: ['students', 'student-create', 'student-edit', 'student-view', 'student-destination'] },
      { path: '/admin/destination-submissions', label: '去向审核', icon: 'clipboard', names: ['destination-review'] },
      { path: '/admin/graduate-records', label: '全校查询', icon: 'chart', names: ['graduate-records'] },
      { path: '/admin/statistics', label: '分类统计', icon: 'trending', names: ['destination-statistics'] },
    ]
  }
  const items = [
    { path: '/', label: '工作台', icon: 'home', names: ['home'] },
    { path: '/me/profile', label: '我的档案', icon: 'profile', names: ['my-profile'] },
    { path: '/alumni', label: '校友圈', icon: 'alumni', names: ['alumni'] },
  ]
  if (destinationEligible.value) {
    items.push({ path: '/me/destination', label: '我的去向', icon: 'destination', names: ['my-destination'] })
  }
  return items
})

const moreItems = computed(() => {
  if (!isAdmin.value) {
    return []
  }
  const items = [
    { path: '/catalog', label: '学院专业', icon: 'building', names: ['catalog', 'college-create', 'college-edit', 'major-create', 'major-edit'] },
  ]
  if (isSuperAdmin.value) {
    items.push({ path: '/students/import', label: '名册导入', icon: 'import', names: ['student-import'] })
    items.push({ path: '/admin/accounts', label: '管理员账号', icon: 'settings', names: ['admin-accounts', 'admin-create', 'admin-edit'] })
  }
  return items
})

function isItemActive(item) {
  return item.names.includes(route.name)
}

function closeMenus() {
  menuOpen.value = false
  userOpen.value = false
  if (moreDetails.value) {
    moreDetails.value.open = false
  }
}

function toggleMobileMenu() {
  menuOpen.value = !menuOpen.value
  if (menuOpen.value) {
    userOpen.value = false
    if (moreDetails.value) moreDetails.value.open = false
  }
}

function toggleUserMenu() {
  userOpen.value = !userOpen.value
  if (userOpen.value) {
    menuOpen.value = false
    if (moreDetails.value) moreDetails.value.open = false
  }
}

function handleDocumentClick(event) {
  if (headerRef.value && !headerRef.value.contains(event.target)) {
    closeMenus()
  } else if (moreDetails.value && !moreDetails.value.contains(event.target)) {
    moreDetails.value.open = false
  }
}

function handleKeydown(event) {
  if (event.key === 'Escape') {
    closeMenus()
  }
}

watch(() => route.fullPath, closeMenus)
watch(currentUser, async (user) => {
  if (user?.role === 'STUDENT') {
    await refreshDestinationEligibility()
  } else {
    resetDestinationEligibility()
  }
}, { immediate: true })

async function signOut() {
  signingOut.value = true
  closeMenus()
  try {
    await logout()
  } catch {
    // 服务端会话可能已过期，本地仍然清理。
  } finally {
    clearCurrentUser()
    resetDestinationEligibility()
    signingOut.value = false
    await router.push({ name: 'login' })
  }
}

onMounted(() => {
  document.addEventListener('click', handleDocumentClick)
  document.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  document.removeEventListener('click', handleDocumentClick)
  document.removeEventListener('keydown', handleKeydown)
})
</script>
