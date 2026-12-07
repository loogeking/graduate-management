import { createRouter, createWebHistory } from 'vue-router'
import { refreshCurrentUser, currentUser } from '../auth/session'
import { refreshDestinationEligibility } from '../auth/destinationAccess'
import HomeView from '../views/HomeView.vue'
import LoginView from '../views/LoginView.vue'
import AdminAccountView from '../views/AdminAccountView.vue'
import AdminFormView from '../views/AdminFormView.vue'
import CatalogView from '../views/CatalogView.vue'
import CollegeFormView from '../views/CollegeFormView.vue'
import MajorFormView from '../views/MajorFormView.vue'
import StudentProfileListView from '../views/StudentProfileListView.vue'
import StudentProfileFormView from '../views/StudentProfileFormView.vue'
import StudentImportView from '../views/StudentImportView.vue'
import MyProfileView from '../views/MyProfileView.vue'
import MyDestinationView from '../views/MyDestinationView.vue'
import DestinationReviewView from '../views/DestinationReviewView.vue'
import AdminCurrentDestinationView from '../views/AdminCurrentDestinationView.vue'
import GraduateRecordsView from '../views/GraduateRecordsView.vue'
import AlumniCircleView from '../views/AlumniCircleView.vue'
import DestinationStatisticsView from '../views/DestinationStatisticsView.vue'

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
      path: '/admin/accounts/new',
      name: 'admin-create',
      component: AdminFormView,
      meta: { requiresAuth: true, roles: ['SUPER_ADMIN'] },
    },
    {
      path: '/admin/accounts/:id/edit',
      name: 'admin-edit',
      component: AdminFormView,
      meta: { requiresAuth: true, roles: ['SUPER_ADMIN'] },
    },
    {
      path: '/catalog',
      name: 'catalog',
      component: CatalogView,
      meta: { requiresAuth: true, roles: ['ADMIN', 'SUPER_ADMIN'] },
    },
    {
      path: '/catalog/colleges/new',
      name: 'college-create',
      component: CollegeFormView,
      meta: { requiresAuth: true, roles: ['SUPER_ADMIN'] },
    },
    {
      path: '/catalog/colleges/:id/edit',
      name: 'college-edit',
      component: CollegeFormView,
      meta: { requiresAuth: true, roles: ['SUPER_ADMIN'] },
    },
    {
      path: '/catalog/majors/new',
      name: 'major-create',
      component: MajorFormView,
      meta: { requiresAuth: true, roles: ['SUPER_ADMIN'] },
    },
    {
      path: '/catalog/majors/:id/edit',
      name: 'major-edit',
      component: MajorFormView,
      meta: { requiresAuth: true, roles: ['SUPER_ADMIN'] },
    },
    {
      path: '/students',
      name: 'students',
      component: StudentProfileListView,
      meta: { requiresAuth: true, roles: ['ADMIN', 'SUPER_ADMIN'] },
    },
    {
      path: '/students/new',
      name: 'student-create',
      component: StudentProfileFormView,
      meta: { requiresAuth: true, roles: ['ADMIN', 'SUPER_ADMIN'] },
    },
    {
      path: '/students/:id/edit',
      name: 'student-edit',
      component: StudentProfileFormView,
      meta: { requiresAuth: true, roles: ['ADMIN', 'SUPER_ADMIN'] },
    },
    {
      path: '/students/:id',
      name: 'student-view',
      component: StudentProfileFormView,
      meta: { requiresAuth: true, roles: ['ADMIN', 'SUPER_ADMIN'] },
    },
    {
      path: '/students/import',
      name: 'student-import',
      component: StudentImportView,
      meta: { requiresAuth: true, roles: ['SUPER_ADMIN'] },
    },
    {
      path: '/me/profile',
      name: 'my-profile',
      component: MyProfileView,
      meta: { requiresAuth: true, roles: ['STUDENT'] },
    },
    {
      path: '/me/destination',
      name: 'my-destination',
      component: MyDestinationView,
      meta: { requiresAuth: true, roles: ['STUDENT'] },
    },
    {
      path: '/admin/destination-submissions',
      name: 'destination-review',
      component: DestinationReviewView,
      meta: { requiresAuth: true, roles: ['ADMIN', 'SUPER_ADMIN'] },
    },
    {
      path: '/students/:id/destination',
      name: 'student-destination',
      component: AdminCurrentDestinationView,
      meta: { requiresAuth: true, roles: ['ADMIN', 'SUPER_ADMIN'] },
    },
    {
      path: '/admin/graduate-records',
      name: 'graduate-records',
      component: GraduateRecordsView,
      meta: { requiresAuth: true, roles: ['ADMIN', 'SUPER_ADMIN'] },
    },
    {
      path: '/admin/statistics',
      name: 'destination-statistics',
      component: DestinationStatisticsView,
      meta: { requiresAuth: true, roles: ['ADMIN', 'SUPER_ADMIN'] },
    },
    {
      path: '/alumni',
      name: 'alumni',
      component: AlumniCircleView,
      meta: { requiresAuth: true, roles: ['STUDENT'] },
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
    // 未到毕业日期时「我的去向」不开放，直接访问也退回我的档案。
    if (to.name === 'my-destination' && user.role === 'STUDENT') {
      const eligible = await refreshDestinationEligibility()
      if (!eligible) {
        return { name: 'my-profile' }
      }
    }
    return true
  } catch {
    currentUser.value = null
    return { name: 'login', query: { redirect: to.fullPath } }
  }
})

export default router
