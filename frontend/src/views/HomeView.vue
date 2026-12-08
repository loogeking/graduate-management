<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '../components/AppIcon.vue'
import { currentUser } from '../auth/session'
import { destinationEligible } from '../auth/destinationAccess'
import { getDestinationStatistics } from '../api/statistics'
import {
  getMyCurrentDestination,
  listMySubmissions,
  listReviewSubmissions,
} from '../api/destination'
import { listGraduateRecords } from '../api/graduateRecords'
import { getMyProfile } from '../api/studentProfile'
import { listAlumniCircle } from '../api/alumni'
import {
  destinationTypeLabel,
  submissionStatusClass,
  submissionStatusLabel,
} from '../constants/destination'
import { formatProvinceCity } from '../constants/chinaRegions'

const isAdmin = computed(() => ['ADMIN', 'SUPER_ADMIN'].includes(currentUser.value?.role))
const roleLabel = computed(() => {
  if (currentUser.value?.role === 'SUPER_ADMIN') return '超级管理员'
  if (currentUser.value?.role === 'ADMIN') return '学院管理员'
  return '学生'
})
const currentYear = new Date().getFullYear()

const loading = ref(true)
const errorMessage = ref('')

// 管理员工作台数据
const statistics = ref(null)
const pending = ref({ total: 0, items: [] })
const recentGraduates = ref([])

// 学生工作台数据
const profile = ref(null)
const submissions = ref([])
const currentDestination = ref(null)
const alumni = ref([])

const summary = computed(() => statistics.value?.summary || {
  employed: 0,
  furtherStudy: 0,
  unemployed: 0,
  unconfirmed: 0,
  total: 0,
})
const totalGraduates = computed(() => statistics.value?.totalStudents ?? summary.value.total)
const pendingTotal = computed(() => pending.value?.total || 0)
const pendingItems = computed(() => pending.value?.items || [])
const employmentRate = computed(() => percent(summary.value.employed, summary.value.total))
const studyRate = computed(() => percent(summary.value.furtherStudy, summary.value.total))

const legend = computed(() => [
  { label: '就业', value: summary.value.employed, color: '#2b866b' },
  { label: '升学', value: summary.value.furtherStudy, color: '#1f718c' },
  { label: '待业', value: summary.value.unemployed, color: '#d7a545' },
  { label: '待确认', value: summary.value.unconfirmed, color: '#c4d0d9' },
])

const donutStyle = computed(() => {
  const total = summary.value.total
  if (!total) {
    return { background: 'conic-gradient(#e5edf2 0 100%)' }
  }
  let acc = 0
  const parts = legend.value.map((item) => {
    const start = acc
    acc += (item.value / total) * 100
    return `${item.color} ${start.toFixed(2)}% ${acc.toFixed(2)}%`
  })
  return { background: `conic-gradient(${parts.join(', ')})` }
})

const collegeBars = computed(() => {
  const groups = statistics.value?.groups || []
  const map = new Map()
  for (const group of groups) {
    const key = group.collegeName || '未命名学院'
    const entry = map.get(key) || {
      collegeName: key,
      total: 0,
      employed: 0,
      furtherStudy: 0,
    }
    entry.total += group.counts.total
    entry.employed += group.counts.employed
    entry.furtherStudy += group.counts.furtherStudy
    map.set(key, entry)
  }
  const list = [...map.values()].sort((a, b) => b.total - a.total)
  const max = Math.max(1, ...list.map((item) => item.total))
  return list.map((item) => ({ ...item, width: Math.round((item.total / max) * 100) }))
})

const sortedSubmissions = computed(() => [...submissions.value]
  .sort((a, b) => String(b.createdAt || '').localeCompare(String(a.createdAt || ''))))
const latestSubmission = computed(() => sortedSubmissions.value[0] || null)
const recentSubmissions = computed(() => sortedSubmissions.value.slice(0, 4))
const graduationYear = computed(() => (profile.value?.graduationDate
  ? String(profile.value.graduationDate).slice(0, 4)
  : '—'))

function percent(value, total) {
  if (!total) return 0
  return Math.round((value / total) * 100)
}

function formatDate(value) {
  if (!value) return '—'
  return String(value).slice(0, 10)
}

function formatDateTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

async function loadDashboard() {
  loading.value = true
  errorMessage.value = ''
  try {
    if (isAdmin.value) {
      await loadAdminDashboard()
    } else {
      await loadStudentDashboard()
    }
  } finally {
    loading.value = false
  }
}

async function loadAdminDashboard() {
  const results = await Promise.allSettled([
    getDestinationStatistics(),
    listReviewSubmissions({ status: 'PENDING', pageSize: 5 }),
    listGraduateRecords({ pageSize: 6 }),
  ])
  const failed = []
  const [statsResult, pendingResult, recentResult] = results

  if (statsResult.status === 'fulfilled') {
    statistics.value = statsResult.value
  } else {
    failed.push('分类统计')
  }
  if (pendingResult.status === 'fulfilled') {
    pending.value = pendingResult.value || { total: 0, items: [] }
  } else {
    failed.push('待审核队列')
  }
  if (recentResult.status === 'fulfilled') {
    recentGraduates.value = recentResult.value?.items || []
  } else {
    failed.push('毕业生列表')
  }

  if (failed.length) {
    errorMessage.value = `部分数据暂时未能加载：${failed.join('、')}。可稍后刷新重试。`
  }
}

async function loadStudentDashboard() {
  const results = await Promise.allSettled([
    getMyProfile(),
    listMySubmissions(),
    getMyCurrentDestination(),
    listAlumniCircle({ pageSize: 3 }),
  ])
  const failed = []
  const [profileResult, submissionResult, currentResult, alumniResult] = results

  if (profileResult.status === 'fulfilled') {
    profile.value = profileResult.value
  } else {
    failed.push('个人档案')
  }
  if (submissionResult.status === 'fulfilled') {
    submissions.value = submissionResult.value || []
  } else {
    failed.push('申请记录')
  }
  if (currentResult.status === 'fulfilled') {
    currentDestination.value = currentResult.value
  } else {
    failed.push('当前去向')
  }
  if (alumniResult.status === 'fulfilled') {
    alumni.value = alumniResult.value?.items || []
  } else {
    failed.push('校友动态')
  }

  if (failed.length) {
    errorMessage.value = `部分内容暂时未能加载：${failed.join('、')}。可稍后刷新重试。`
  }
}

onMounted(loadDashboard)
</script>

<template>
  <main class="main-content">
    <!-- ===================== 管理员工作台 ===================== -->
    <template v-if="isAdmin">
      <section class="hero">
        <div class="hero-inner">
          <div class="hero-copy">
            <p class="hero-kicker">GRADUATE OPERATIONS · {{ currentYear }}</p>
            <h1>让每一份毕业去向，<br />都留下清晰的<em>数据回响</em>。</h1>
            <p class="hero-lead">
              汇集毕业生的档案、去向申请与审核结果，用统一的台账和统计口径，
              把离校前后的每一次选择都记录完整。
            </p>
            <div class="hero-meta">
              <span>{{ roleLabel }}</span>
              <span>{{ currentUser?.loginNo }}</span>
              <span>2025 届去向采集</span>
            </div>
            <div class="hero-actions">
              <RouterLink class="button button-primary" to="/admin/destination-submissions">
                处理待审核
              </RouterLink>
              <RouterLink class="button button-ghost" to="/admin/statistics">
                查看分类统计
              </RouterLink>
            </div>
          </div>
          <aside class="hero-side">
            <div class="hero-side-label">
              <span>2025 届概览</span>
              <strong>实时</strong>
            </div>
            <div class="hero-metrics">
              <div class="hero-metric">
                <strong>{{ totalGraduates }}</strong>
                <span>有效毕业生</span>
              </div>
              <div class="hero-metric">
                <strong>{{ pendingTotal }}</strong>
                <span>待审核申请</span>
              </div>
              <div class="hero-metric">
                <strong>{{ employmentRate }}%</strong>
                <span>就业率</span>
              </div>
              <div class="hero-metric">
                <strong>{{ studyRate }}%</strong>
                <span>升学率</span>
              </div>
            </div>
            <p class="hero-note">
              <AppIcon name="sparkle" :size="14" />
              统计口径为已到毕业日期的有效档案，数据来自演示种子。
            </p>
          </aside>
        </div>
      </section>

      <p v-if="errorMessage" class="notice notice-alert" role="status">{{ errorMessage }}</p>

      <section class="stat-grid" aria-label="核心统计">
        <article class="stat-card" data-tone="slate">
          <div class="stat-top"><span class="stat-icon"><AppIcon name="users" :size="19" /></span></div>
          <p class="stat-value">{{ totalGraduates }}</p>
          <p class="stat-label">有效毕业生</p>
          <p class="stat-hint">已到毕业日期的在册档案</p>
        </article>
        <article class="stat-card" data-tone="green">
          <div class="stat-top"><span class="stat-icon"><AppIcon name="briefcase" :size="19" /></span></div>
          <p class="stat-value">{{ summary.employed }}</p>
          <p class="stat-label">就业</p>
          <p class="stat-hint">占比 {{ percent(summary.employed, summary.total) }}%</p>
        </article>
        <article class="stat-card" data-tone="gold">
          <div class="stat-top"><span class="stat-icon"><AppIcon name="book" :size="19" /></span></div>
          <p class="stat-value">{{ summary.furtherStudy }}</p>
          <p class="stat-label">升学</p>
          <p class="stat-hint">占比 {{ percent(summary.furtherStudy, summary.total) }}%</p>
        </article>
        <article class="stat-card" data-tone="amber">
          <div class="stat-top"><span class="stat-icon"><AppIcon name="clock" :size="19" /></span></div>
          <p class="stat-value">{{ summary.unconfirmed }}</p>
          <p class="stat-label">待确认</p>
          <p class="stat-hint">尚无当前有效去向</p>
        </article>
      </section>

      <div class="dashboard-grid">
        <section class="panel">
          <div class="panel-head">
            <div>
              <h2>2025 届去向构成</h2>
              <p>四类去向按有效毕业生汇总</p>
            </div>
            <RouterLink class="panel-link" to="/admin/statistics">查看明细 →</RouterLink>
          </div>
          <div class="chart-layout">
            <div class="donut" :style="donutStyle">
              <div class="donut-center">
                <strong>{{ summary.total }}</strong>
                <span>毕业生</span>
              </div>
            </div>
            <div class="legend">
              <div v-for="item in legend" :key="item.label" class="legend-item">
                <span class="legend-dot" :style="{ background: item.color }"></span>
                <div class="legend-copy">
                  <span>{{ item.label }}</span>
                  <strong>{{ item.value }}<small>{{ percent(item.value, summary.total) }}%</small></strong>
                </div>
              </div>
            </div>
          </div>
        </section>

        <section class="panel">
          <div class="panel-head">
            <div>
              <h2>学院分布</h2>
              <p>按有效毕业生人数排序</p>
            </div>
          </div>
          <div v-if="collegeBars.length" class="progress-list">
            <div v-for="college in collegeBars" :key="college.collegeName" class="progress-row">
              <div class="progress-meta">
                <span>{{ college.collegeName }}</span>
                <strong>{{ college.total }} 人</strong>
              </div>
              <div class="progress-track">
                <div class="progress-fill" :style="{ width: college.width + '%' }"></div>
              </div>
              <small class="progress-sub">就业 {{ college.employed }} · 升学 {{ college.furtherStudy }}</small>
            </div>
          </div>
          <p v-else class="empty-state">{{ loading ? '正在统计…' : '暂无统计数据。' }}</p>
        </section>
      </div>

      <div class="dashboard-grid">
        <section class="panel">
          <div class="panel-head">
            <div>
              <h2>待审核队列</h2>
              <p>学生提交去向申请后需在此确认</p>
            </div>
            <RouterLink class="panel-link" to="/admin/destination-submissions">
              全部 {{ pendingTotal }} 条 →
            </RouterLink>
          </div>
          <div v-if="pendingItems.length" class="todo-list">
            <RouterLink
              v-for="item in pendingItems"
              :key="item.id"
              class="todo-item"
              to="/admin/destination-submissions"
            >
              <span class="todo-avatar">{{ item.studentName?.slice(0, 1) }}</span>
              <span class="todo-copy">
                <strong>{{ item.studentName }}</strong>
                <small>{{ item.collegeName }} · {{ destinationTypeLabel(item.destinationType) }} · {{ formatDateTime(item.createdAt) }}</small>
              </span>
              <span class="todo-action">审核</span>
            </RouterLink>
          </div>
          <p v-else class="empty-state">{{ loading ? '正在加载…' : '暂无待审核申请。' }}</p>
          <div class="quick-grid">
            <RouterLink class="quick-link" to="/students"><AppIcon name="users" :size="15" />学生档案</RouterLink>
            <RouterLink class="quick-link" to="/admin/graduate-records"><AppIcon name="chart" :size="15" />全校查询</RouterLink>
            <RouterLink class="quick-link" to="/admin/statistics"><AppIcon name="trending" :size="15" />分类统计</RouterLink>
            <RouterLink class="quick-link" to="/catalog"><AppIcon name="building" :size="15" />学院专业</RouterLink>
          </div>
        </section>

        <section class="panel">
          <div class="panel-head">
            <div>
              <h2>最近毕业生</h2>
              <p>档案与当前去向</p>
            </div>
            <RouterLink class="panel-link" to="/admin/graduate-records">更多 →</RouterLink>
          </div>
          <div v-if="recentGraduates.length" class="todo-list">
            <div v-for="item in recentGraduates" :key="item.studentProfileId" class="todo-item">
              <span class="todo-avatar">{{ item.studentName?.slice(0, 1) }}</span>
              <span class="todo-copy">
                <strong>{{ item.studentName }}</strong>
                <small>{{ item.collegeName }} · {{ item.majorName }}</small>
              </span>
              <span class="state-pill" :class="item.hasCurrentDestination ? 'state-enabled' : 'state-pending'">
                {{ item.hasCurrentDestination ? destinationTypeLabel(item.destinationType) : '待确认' }}
              </span>
            </div>
          </div>
          <p v-else class="empty-state">{{ loading ? '正在加载…' : '暂无毕业生数据。' }}</p>
        </section>
      </div>
    </template>

    <!-- ===================== 学生工作台 ===================== -->
    <template v-else>
      <section class="hero">
        <div class="hero-inner">
          <div class="hero-copy">
            <p class="hero-kicker">MY GRADUATION · {{ currentYear }}</p>
            <h1>{{ profile?.studentName || '同学' }}，祝你<br />前程似锦，<em>一路有光</em>。</h1>
            <p class="hero-lead">
              在这里查看个人档案、填报毕业去向、跟进审核进度，
              也能看看同届同学都走向了哪里。
            </p>
            <div class="hero-meta">
              <span>{{ profile?.studentNo || currentUser?.loginNo }}</span>
              <span v-if="profile">{{ profile.collegeName }}</span>
              <span v-if="profile">{{ profile.majorName }}</span>
            </div>
            <div class="hero-actions">
              <RouterLink
                v-if="destinationEligible"
                class="button button-primary"
                to="/me/destination"
              >
                填写 / 更新去向
              </RouterLink>
              <RouterLink v-else class="button button-primary" to="/me/profile">
                完善我的档案
              </RouterLink>
              <RouterLink class="button button-ghost" to="/alumni">逛逛校友圈</RouterLink>
            </div>
          </div>
          <aside class="hero-side">
            <div class="hero-side-label">
              <span>我的毕业季</span>
              <strong>{{ graduationYear }} 届</strong>
            </div>
            <div class="hero-metrics">
              <div class="hero-metric">
                <strong>{{ graduationYear }}</strong>
                <span>毕业年份</span>
              </div>
              <div class="hero-metric">
                <strong>{{ submissions.length }}</strong>
                <span>申请记录</span>
              </div>
              <div class="hero-metric">
                <strong>{{ destinationEligible ? '已开放' : '未开放' }}</strong>
                <span>去向资格</span>
              </div>
              <div class="hero-metric">
                <strong>{{ currentDestination ? '已确认' : '待确认' }}</strong>
                <span>当前去向</span>
              </div>
            </div>
            <p class="hero-note">
              <AppIcon name="sparkle" :size="14" />
              去向信息审核通过后，会同步出现在校友圈里。
            </p>
          </aside>
        </div>
      </section>

      <p v-if="errorMessage" class="notice notice-alert" role="status">{{ errorMessage }}</p>

      <section class="stat-grid" aria-label="我的概览">
        <article class="stat-card" data-tone="slate">
          <div class="stat-top"><span class="stat-icon"><AppIcon name="profile" :size="19" /></span></div>
          <p class="stat-value">{{ profile ? '在册' : '待补' }}</p>
          <p class="stat-label">学生档案</p>
          <p class="stat-hint">{{ profile?.collegeName || '请完善个人信息' }}</p>
        </article>
        <article class="stat-card" data-tone="green">
          <div class="stat-top"><span class="stat-icon"><AppIcon name="check" :size="19" /></span></div>
          <p class="stat-value">{{ destinationEligible ? '已开放' : '未开放' }}</p>
          <p class="stat-label">去向填报资格</p>
          <p class="stat-hint">毕业日期 {{ formatDate(profile?.graduationDate) }}</p>
        </article>
        <article class="stat-card" data-tone="gold">
          <div class="stat-top"><span class="stat-icon"><AppIcon name="clipboard" :size="19" /></span></div>
          <p class="stat-value">{{ latestSubmission ? submissionStatusLabel(latestSubmission.status) : '未提交' }}</p>
          <p class="stat-label">最新申请</p>
          <p class="stat-hint">{{ latestSubmission ? formatDateTime(latestSubmission.createdAt) : '还没有提交记录' }}</p>
        </article>
        <article class="stat-card" data-tone="amber">
          <div class="stat-top"><span class="stat-icon"><AppIcon name="destination" :size="19" /></span></div>
          <p class="stat-value">{{ currentDestination ? destinationTypeLabel(currentDestination.destinationType) : '待确认' }}</p>
          <p class="stat-label">当前去向</p>
          <p class="stat-hint">{{ currentDestination?.employerOrSchool || '审核通过后生效' }}</p>
        </article>
      </section>

      <div class="dashboard-grid">
        <section class="panel">
          <div class="panel-head">
            <div>
              <h2>个人档案摘要</h2>
              <p>由学院管理员维护，如有错误请联系管理员</p>
            </div>
            <RouterLink class="panel-link" to="/me/profile">查看完整档案 →</RouterLink>
          </div>
          <dl v-if="profile" class="service-details profile-facts">
            <div><dt>学号</dt><dd>{{ profile.studentNo }}</dd></div>
            <div><dt>姓名</dt><dd>{{ profile.studentName }}</dd></div>
            <div><dt>学院</dt><dd>{{ profile.collegeName }}</dd></div>
            <div><dt>专业</dt><dd>{{ profile.majorName }}</dd></div>
            <div><dt>入学届</dt><dd>{{ profile.admissionYear }}</dd></div>
            <div><dt>毕业日期</dt><dd>{{ formatDate(profile.graduationDate) }}</dd></div>
          </dl>
          <p v-else class="empty-state">{{ loading ? '正在加载档案…' : '尚未建立学生档案，请联系学院管理员。' }}</p>
        </section>

        <section class="panel">
          <div class="panel-head">
            <div>
              <h2>当前去向</h2>
              <p>审核通过后成为当前有效去向</p>
            </div>
          </div>
          <div v-if="currentDestination" class="destination-spotlight">
            <span class="state-pill state-enabled">{{ destinationTypeLabel(currentDestination.destinationType) }}</span>
            <strong>{{ currentDestination.employerOrSchool || destinationTypeLabel(currentDestination.destinationType) }}</strong>
            <p>{{ formatProvinceCity(currentDestination.locationProvince, currentDestination.locationCity) || '—' }}</p>
            <p v-if="currentDestination.studyMajor">升学专业：{{ currentDestination.studyMajor }}</p>
            <p v-if="currentDestination.employmentDate">就业日期：{{ formatDate(currentDestination.employmentDate) }}</p>
            <p v-if="currentDestination.enrollmentDate">入学日期：{{ formatDate(currentDestination.enrollmentDate) }}</p>
            <RouterLink v-if="destinationEligible" class="button button-quiet" to="/me/destination">更新去向</RouterLink>
          </div>
          <div v-else class="destination-spotlight">
            <span class="state-pill state-pending">待确认</span>
            <strong>{{ latestSubmission?.status === 'PENDING' ? '申请审核中' : '尚未确认去向' }}</strong>
            <p>
              {{ latestSubmission?.status === 'PENDING'
                ? '你的申请已提交，管理员审核通过后这里会显示当前去向。'
                : '填写毕业去向并提交审核，通过后即成为你的当前有效去向。' }}
            </p>
            <RouterLink v-if="destinationEligible" class="button button-primary" to="/me/destination">填写毕业去向</RouterLink>
          </div>
        </section>
      </div>

      <div class="dashboard-grid">
        <section class="panel">
          <div class="panel-head">
            <div>
              <h2>申请记录</h2>
              <p>最近 {{ recentSubmissions.length }} 次提交与审核结果</p>
            </div>
            <RouterLink v-if="destinationEligible" class="panel-link" to="/me/destination">去填报 →</RouterLink>
          </div>
          <div v-if="recentSubmissions.length" class="timeline">
            <div v-for="item in recentSubmissions" :key="item.id" class="timeline-item">
              <span class="timeline-dot"></span>
              <div class="timeline-copy">
                <strong>
                  {{ destinationTypeLabel(item.destinationType) }}
                  <span class="state-pill" :class="submissionStatusClass(item.status)">{{ submissionStatusLabel(item.status) }}</span>
                </strong>
                <small>{{ formatDateTime(item.createdAt) }}</small>
                <p v-if="item.reviewComment">审核意见：{{ item.reviewComment }}</p>
              </div>
            </div>
          </div>
          <p v-else class="empty-state">{{ loading ? '正在加载申请记录…' : '还没有提交过去向申请。' }}</p>
        </section>

        <section class="panel">
          <div class="panel-head">
            <div>
              <h2>去向资格</h2>
              <p>毕业日期到达后开放填报</p>
            </div>
          </div>
          <div class="eligibility-box" :class="destinationEligible ? 'is-open' : 'is-waiting'">
            <span class="state-pill" :class="destinationEligible ? 'state-enabled' : 'state-pending'">
              {{ destinationEligible ? '可以填报' : '尚未开放' }}
            </span>
            <strong>毕业日期 {{ formatDate(profile?.graduationDate) }}</strong>
            <p>
              {{ destinationEligible
                ? '已达到毕业日期，可以提交或更新去向信息。'
                : '毕业日期到达后，系统会自动开放去向填报入口。' }}
            </p>
          </div>
          <div class="quick-grid">
            <RouterLink class="quick-link" to="/me/profile"><AppIcon name="profile" :size="15" />我的档案</RouterLink>
            <RouterLink class="quick-link" to="/alumni"><AppIcon name="alumni" :size="15" />校友圈</RouterLink>
          </div>
        </section>
      </div>

      <section class="panel recent-card">
        <div class="panel-head">
          <div>
            <h2>校友动态</h2>
            <p>看看同届同学都走向了哪里</p>
          </div>
          <RouterLink class="panel-link" to="/alumni">进入校友圈 →</RouterLink>
        </div>
        <div v-if="alumni.length" class="alumni-grid">
          <article v-for="(item, index) in alumni" :key="index" class="alumni-card">
            <div class="alumni-card-top">
              <span class="alumni-avatar">{{ item.studentName?.slice(0, 1) }}</span>
              <div>
                <strong>{{ item.studentName }}</strong>
                <small>{{ item.graduationYear }} 届 · {{ item.majorName }}</small>
              </div>
            </div>
            <span class="state-pill state-enabled">{{ destinationTypeLabel(item.destinationType) }}</span>
            <p>{{ item.employerOrSchool || '—' }}</p>
            <small class="alumni-place">{{ formatProvinceCity(item.locationProvince, item.locationCity) || '—' }}</small>
          </article>
        </div>
        <p v-else class="empty-state">{{ loading ? '正在加载校友动态…' : '暂时还没有校友动态。' }}</p>
      </section>
    </template>
  </main>
</template>
