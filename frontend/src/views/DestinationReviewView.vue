<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ApiError, getColleges } from '../api/client'
import { reviewSubmission, listReviewSubmissions } from '../api/destination'
import { currentUser } from '../auth/session'
import {
  SUBMISSION_STATUSES,
  destinationTypeLabel,
  submissionStatusClass,
  submissionStatusLabel,
} from '../constants/destination'

const colleges = ref([])
const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const submitting = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

const filters = reactive({
  status: 'PENDING',
  collegeId: '',
  keyword: '',
})

const reviewTarget = ref(null)
const reviewDecision = ref('APPROVED')
const reviewComment = ref('')

const isSuperAdmin = computed(() => currentUser.value?.role === 'SUPER_ADMIN')
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const reviewTitle = computed(() => (reviewDecision.value === 'RETURNED' ? '退回申请' : '审核通过'))
const canConfirmReview = computed(() => {
  if (submitting.value) {
    return false
  }
  if (reviewDecision.value === 'RETURNED') {
    return reviewComment.value.trim().length > 0
  }
  return true
})

function describeError(error, fallback) {
  return error instanceof ApiError ? error.message : fallback
}

function formatDateTime(value) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(0, 16)
}

function formatLocation(province, city) {
  if (!province) {
    return '—'
  }
  return city && city !== province ? `${province} ${city}` : province
}

async function loadColleges() {
  if (!isSuperAdmin.value) {
    return
  }
  try {
    colleges.value = await getColleges()
  } catch (error) {
    errorMessage.value = describeError(error, '学院列表加载失败。')
  }
}

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await listReviewSubmissions({
      status: filters.status || undefined,
      collegeId: isSuperAdmin.value && filters.collegeId ? filters.collegeId : undefined,
      keyword: filters.keyword.trim() || undefined,
      page: page.value,
      pageSize: pageSize.value,
    })
    items.value = result.items
    total.value = result.total
  } catch (error) {
    errorMessage.value = describeError(error, '审核队列加载失败。')
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function resetFilters() {
  filters.status = 'PENDING'
  filters.collegeId = ''
  filters.keyword = ''
  search()
}

function goPage(delta) {
  const next = page.value + delta
  if (next < 1 || next > totalPages.value) {
    return
  }
  page.value = next
  load()
}

function openReview(item, decision) {
  reviewTarget.value = item
  reviewDecision.value = decision
  reviewComment.value = ''
  errorMessage.value = ''
  successMessage.value = ''
}

function closeReview() {
  reviewTarget.value = null
  reviewComment.value = ''
}

async function confirmReview() {
  if (!reviewTarget.value || !canConfirmReview.value) {
    return
  }
  submitting.value = true
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await reviewSubmission(
      reviewTarget.value.id,
      reviewDecision.value,
      reviewComment.value.trim(),
    )
    successMessage.value = reviewDecision.value === 'APPROVED'
      ? `已通过 ${reviewTarget.value.studentName}（${reviewTarget.value.studentNo}）的去向申请。`
      : `已退回 ${reviewTarget.value.studentName}（${reviewTarget.value.studentNo}）的去向申请，学生可修改后重新提交。`
    closeReview()
    await load()
  } catch (error) {
    errorMessage.value = describeError(error, '审核失败，请稍后重试。')
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await loadColleges()
  await load()
})
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">DESTINATION REVIEW</p>
        <h1>去向审核</h1>
      </div>
      <button class="button button-quiet" type="button" :disabled="loading" @click="load">
        {{ loading ? '正在加载' : '刷新列表' }}
      </button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage" class="notice notice-success" role="status">{{ successMessage }}</p>

    <section class="form-panel">
      <div class="section-title">
        <h2>审核队列</h2>
        <span>共 {{ total }} 条</span>
      </div>

      <div class="filter-bar">
        <select v-model="filters.status" @change="search()">
          <option value="">全部状态</option>
          <option v-for="status in SUBMISSION_STATUSES" :key="status.value" :value="status.value">
            {{ status.label }}
          </option>
        </select>
        <select v-if="isSuperAdmin" v-model="filters.collegeId" @change="search()">
          <option value="">全部学院</option>
          <option v-for="college in colleges" :key="college.id" :value="String(college.id)">
            {{ college.collegeName }}
          </option>
        </select>
        <input v-model="filters.keyword" placeholder="学号或姓名" @keyup.enter="search">
        <button class="button" type="button" @click="search">查询</button>
        <button class="button button-quiet" type="button" @click="resetFilters">重置</button>
      </div>

      <p v-if="!isSuperAdmin" class="muted-copy scope-hint">学院管理员只显示本学院学生的申请。</p>

      <div v-if="items.length" class="table-scroll">
        <table class="review-table">
          <thead>
            <tr>
              <th>学号</th><th>姓名</th><th>学院</th><th>专业</th><th>毕业日期</th>
              <th>类别</th><th>单位 / 院校</th><th>地点</th><th>状态</th><th>提交时间</th><th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id" :class="{ 'row-pending': item.status === 'PENDING' }">
              <td>{{ item.studentNo }}</td>
              <td>{{ item.studentName }}</td>
              <td>{{ item.collegeName }}</td>
              <td>{{ item.majorName }}</td>
              <td>{{ item.graduationDate }}</td>
              <td>{{ destinationTypeLabel(item.destinationType) }}</td>
              <td>{{ item.employerOrSchool || '—' }}</td>
              <td>{{ formatLocation(item.locationProvince, item.locationCity) }}</td>
              <td>
                <span class="state-pill" :class="submissionStatusClass(item.status)">
                  {{ submissionStatusLabel(item.status) }}
                </span>
              </td>
              <td>{{ formatDateTime(item.createdAt) }}</td>
              <td>
                <template v-if="item.status === 'PENDING'">
                  <button class="text-button" type="button" @click="openReview(item, 'APPROVED')">
                    通过
                  </button>
                  <button class="text-button text-button-danger" type="button" @click="openReview(item, 'RETURNED')">
                    退回
                  </button>
                </template>
                <span v-else class="muted-copy">已处理</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else-if="loading" class="empty-state">正在加载审核队列…</p>
      <p v-else class="empty-state">没有符合条件的申请。</p>

      <div v-if="total > pageSize" class="pagination">
        <button class="button button-quiet" type="button" :disabled="page <= 1" @click="goPage(-1)">上一页</button>
        <span>第 {{ page }} / {{ totalPages }} 页</span>
        <button class="button button-quiet" type="button" :disabled="page >= totalPages" @click="goPage(1)">下一页</button>
      </div>
    </section>

    <section v-if="reviewTarget" class="form-panel review-panel">
      <div class="section-title">
        <h2>{{ reviewTitle }}</h2>
        <span>{{ reviewTarget.studentNo }} · {{ reviewTarget.studentName }}</span>
      </div>

      <dl class="service-details review-details">
        <div><dt>学院 / 专业</dt><dd>{{ reviewTarget.collegeName }} · {{ reviewTarget.majorName }}</dd></div>
        <div><dt>去向类别</dt><dd>{{ destinationTypeLabel(reviewTarget.destinationType) }}</dd></div>
        <div><dt>单位 / 院校</dt><dd>{{ reviewTarget.employerOrSchool || '—' }}</dd></div>
        <div><dt>{{ reviewTarget.destinationType === 'FURTHER_STUDY' ? '升学省市' : '就业地点' }}</dt><dd>{{ formatLocation(reviewTarget.locationProvince, reviewTarget.locationCity) }}</dd></div>
        <div v-if="reviewTarget.studyMajor"><dt>升学专业</dt><dd>{{ reviewTarget.studyMajor }}</dd></div>
        <div v-if="reviewTarget.employmentDate"><dt>就业日期</dt><dd>{{ reviewTarget.employmentDate }}</dd></div>
        <div v-if="reviewTarget.enrollmentDate"><dt>入学日期</dt><dd>{{ reviewTarget.enrollmentDate }}</dd></div>
      </dl>

      <div class="current-destination">
        <h3 class="current-title">当前有效去向（审核通过后才会替换）</h3>
        <template v-if="reviewTarget.currentDestinationType">
          <dl class="service-details">
            <div><dt>类别</dt><dd>{{ destinationTypeLabel(reviewTarget.currentDestinationType) }}</dd></div>
            <div><dt>单位 / 院校</dt><dd>{{ reviewTarget.currentEmployerOrSchool || '—' }}</dd></div>
            <div v-if="reviewTarget.currentDestinationType">
              <dt>{{ reviewTarget.currentDestinationType === 'FURTHER_STUDY' ? '升学省市' : '就业地点' }}</dt>
              <dd>{{ formatLocation(reviewTarget.currentLocationProvince, reviewTarget.currentLocationCity) }}</dd>
            </div>
            <div v-if="reviewTarget.currentStudyMajor">
              <dt>升学专业</dt><dd>{{ reviewTarget.currentStudyMajor }}</dd>
            </div>
            <div v-if="reviewTarget.currentEmploymentDate">
              <dt>就业日期</dt><dd>{{ reviewTarget.currentEmploymentDate }}</dd>
            </div>
            <div v-if="reviewTarget.currentEnrollmentDate">
              <dt>入学日期</dt><dd>{{ reviewTarget.currentEnrollmentDate }}</dd>
            </div>
          </dl>
        </template>
        <p v-else class="muted-copy">该学生暂无当前有效去向。</p>
      </div>

      <label class="field review-comment">
        <span>{{ reviewDecision === 'RETURNED' ? '退回意见（必填）' : '审核意见（可选）' }}</span>
        <textarea
          v-model="reviewComment"
          rows="3"
          maxlength="500"
          :placeholder="reviewDecision === 'RETURNED' ? '请写明需要学生修改的内容' : '例如：材料齐全，同意'"
        ></textarea>
      </label>

      <p class="muted-copy hint">
        审核通过后当前有效去向会立即替换并写入审计；退回则继续保留旧的当前去向，学生可修改后重新提交。
      </p>

      <div class="review-actions">
        <button class="button button-primary" type="button" :disabled="!canConfirmReview" @click="confirmReview">
          {{ submitting ? '正在提交' : (reviewDecision === 'RETURNED' ? '确认退回' : '确认通过') }}
        </button>
        <button class="button button-quiet" type="button" :disabled="submitting" @click="closeReview">取消</button>
      </div>
    </section>
  </main>
</template>

<style scoped>
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.filter-bar select,
.filter-bar input {
  min-height: 38px;
  padding: 6px 10px;
  border: 1px solid #d8ded6;
  border-radius: 5px;
  background: #fff;
  color: #242c27;
  font: inherit;
  font-size: 13px;
}

.filter-bar select {
  min-width: 150px;
}

.filter-bar input {
  width: 160px;
}

.scope-hint {
  margin: 0 0 12px;
  font-size: 12px;
}

.table-scroll {
  overflow-x: auto;
}

.review-table {
  /* 内容放得下时铺满卡片；放不下时按单行自然宽度撑开，由外层横向滚动查看 */
  width: auto;
  min-width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.review-table th,
.review-table td {
  padding: 9px 10px;
  border-bottom: 1px solid #edf0ea;
  text-align: left;
  white-space: nowrap;
}

.review-table th {
  color: #6f7a71;
  font-size: 12px;
  font-weight: 600;
}

.row-pending {
  background: #fcfbf4;
}

.text-button-danger {
  margin-left: 8px;
  color: #a33a2a;
}

.pagination {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 16px;
  color: #6f7a71;
  font-size: 12px;
}

.review-panel {
  margin-top: 20px;
}

.review-details {
  margin-top: 12px;
}

.current-destination {
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px solid #edf0ea;
}

.current-title {
  margin: 0 0 8px;
  font-size: 14px;
  color: #3a463c;
}

.review-comment {
  display: block;
  margin-top: 18px;
}

.review-comment textarea {
  width: 100%;
  padding: 8px 10px;
  border: 1px solid #d8ded6;
  border-radius: 5px;
  background: #fff;
  color: #242c27;
  font: inherit;
  font-size: 13px;
  resize: vertical;
}

.review-actions {
  display: flex;
  gap: 12px;
  margin-top: 18px;
}

.hint {
  margin-top: 12px;
  font-size: 12px;
}

.pill-pending {
  background: #fff5dc;
  color: #8a6100;
}

.pill-returned {
  background: #fdecea;
  color: #a33a2a;
}

.pill-approved {
  background: #e7f3e4;
  color: #2f6b31;
}
</style>