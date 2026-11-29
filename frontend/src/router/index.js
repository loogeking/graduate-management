import { createRouter, createWebHistory } from 'vue-router'
import { refreshCurrentUser, currentUser } from '../auth/session'
import HomeView from '../views/HomeView.vue'
import LoginView from '../views/LoginView.vue'
import AdminAccountView from '../views/AdminAccountView.vue'
import CatalogView from '../views/CatalogView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: LoginView,
      meta: { guestOnly: true },
    },
    {
      path: '/',
      name: 'home',
      component: HomeView,
      meta: { requiresAuth: true },
    },
    {
      path: '/admin/accounts',
      name: 'admin-accounts',
      component: AdminAccountView,
      meta: { requiresAuth: true, roles: ['SUPER_ADMIN'] },
    },
    {
      path: '/catalog',
      name: 'catalog',
      component: CatalogView,
      meta: { requiresAuth: true, roles: ['ADMIN', 'SUPER_ADMIN'] },
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/',
    },
  ],
})

router.beforeEach(async (to) => {
  if (to.meta.guestOnly) {
    if (currentUser.value) {
      return { name: 'home' }
    }
    try {
      await refreshCurrentUser()
      return { name: 'home' }
    } catch {
      currentUser.value = null
      return true
    }
  }

  if (!to.meta.requiresAuth) {
    return true
  }

  try {
    const user = await refreshCurrentUser()
    if (to.meta.roles && !to.meta.roles.includes(user.role)) {
      return { name: 'home' }
    }
    return true
  } catch {
    currentUser.value = null
    return { name: 'login', query: { redirect: to.fullPath } }
  }
})

export default router
