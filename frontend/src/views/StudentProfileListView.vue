<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, getColleges, getMajors } from '../api/client'
import { deleteStudentProfile, listStudentProfiles } from '../api/studentProfile'
import { currentUser } from '../auth/session'

const route = useRoute()
const router = useRouter()

const colleges = ref([])
const majors = ref([])
const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const errorMessage = ref('')
const successMessage = ref('')
const includeDeleted = ref(false)

const filters = reactive({
  collegeId: '',
  majorId: '',
  admissionYear: '',
  keyword: '',
})

const isSuperAdmin = computed(() => currentUser.value?.role === 'SUPER_ADMIN')

// 学院管理员只能维护本学院档案；超级管理员可维护全校
function canManage(item) {
  if (isSuperAdmin.value) {
    return true
  }
  return String(item.collegeId) === String(currentUser.value?.collegeId ?? '')
}
const filterMajors = computed(() => majors.value.filter(
  (major) => !filters.collegeId || String(major.collegeId) === String(filters.collegeId),
))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

async function loadCatalog() {
  try {
    const [collegeList, majorList] = await Promise.all([getColleges(), getMajors()])
    colleges.value = collegeList
    majors.value = majorList
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '基础资料加载失败。'
  }
}

async function loadProfiles() {
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await listStudentProfiles({
      page: page.value,
      pageSize: pageSize.value,
      collegeId: filters.collegeId || undefined,
      majorId: filters.majorId || undefined,
      admissionYear: filters.admissionYear || undefined,
      keyword: filters.keyword.trim() || undefined,
      includeDeleted: includeDeleted.value,
    })
    items.value = result.items
    total.value = result.total
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '档案列表加载失败。'
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadProfiles()
}

function resetFilters() {
  filters.collegeId = ''
  filters.majorId = ''
  filters.admissionYear = ''
  filters.keyword = ''
  search()
}

function goPage(delta) {
  const next = page.value + delta
  if (next < 1 || next > totalPages.value) {
    return
  }
  page.value = next
  loadProfiles()
}

function createProfile() {
  router.push({ name: 'student-create' })
}

function editProfile(item) {
  router.push({ name: 'student-edit', params: { id: item.id } })
}

function viewProfile(item) {
  router.push({ name: 'student-view', params: { id: item.id } })
}

function manageDestination(item) {
  router.push({ name: 'student-destination', params: { id: item.id } })
}

async function remove(item) {
  const confirmed = window.confirm(
    `确定逻辑删除 ${item.studentName}（${item.studentNo}）的档案吗？删除后对应账号会被停用，记录仍保留在库中。`,
  )
  if (!confirmed) {
    return
  }
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await deleteStudentProfile(item.id)
    successMessage.value = `已删除学号 ${item.studentNo} 的档案，对应账号已停用。`
    if (items.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await loadProfiles()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '删除失败，请稍后重试。'
  }
}

watch(includeDeleted, () => {
  page.value = 1
  loadProfiles()
})

onMounted(async () => {
  if (route.query.flash) {
    successMessage.value = String(route.query.flash)
  }
  await loadCatalog()
  await loadProfiles()
})
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">STUDENT PROFILES</p>
        <h1>学生档案</h1>
      </div>
      <div class="heading-actions">
        <button class="button button-quiet" type="button" :disabled="loading" @click="loadProfiles">
          {{ loading ? '正在加载' : '刷新列表' }}
        </button>
        <button class="button button-primary" type="button" @click="createProfile">新增档案</button>
      </div>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage" class="notice notice-success" role="status">{{ successMessage }}</p>

    <section class="form-panel">
      <div class="section-title">
        <h2>档案列表</h2>
        <span>共 {{ total }} 条</span>
      </div>

      <div class="filter-bar">
        <select v-model="filters.collegeId" @change="filters.majorId = ''; search()">
          <option value="">全部学院</option>
          <option v-for="college in colleges" :key="college.id" :value="String(college.id)">
            {{ college.collegeName }}
          </option>
        </select>
        <select v-model="filters.majorId" @change="search()">
          <option value="">全部专业</option>
          <option v-for="major in filterMajors" :key="major.id" :value="String(major.id)">
            {{ major.majorName }}
          </option>
        </select>
        <input v-model="filters.admissionYear" type="number" min="1900" max="2100" placeholder="入学届" @keyup.enter="search">
        <input v-model="filters.keyword" placeholder="学号或姓名" @keyup.enter="search">
        <button class="button" type="button" @click="search">查询</button>
        <button class="button button-quiet" type="button" @click="resetFilters">重置</button>
        <label v-if="isSuperAdmin" class="deleted-toggle">
          <input v-model="includeDeleted" type="checkbox">
          <span>显示已删除</span>
        </label>
      </div>

      <table v-if="items.length" class="profile-table">
        <thead>
          <tr>
            <th>学号</th><th>姓名</th><th>学院</th><th>专业</th>
            <th>入学届</th><th>毕业日期</th><th>状态</th><th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.id" :class="{ 'row-deleted': item.deletedAt }">
            <td>{{ item.studentNo }}</td>
            <td>{{ item.studentName }}</td>
            <td>{{ item.collegeName }}</td>
            <td>{{ item.majorName }}</td>
            <td>{{ item.admissionYear }}</td>
            <td>{{ item.graduationDate }}</td>
            <td>
              <span v-if="item.deletedAt" class="state-pill state-disabled">已删除</span>
              <span v-else class="state-pill" :class="item.accountEnabled ? 'state-enabled' : 'state-disabled'">
                {{ item.accountEnabled ? '启用' : '停用' }}
              </span>
            </td>
            <td class="row-actions">
              <button class="text-button" type="button" :disabled="Boolean(item.deletedAt)" @click="manageDestination(item)">
                去向
              </button>
              <template v-if="canManage(item)">
                <button class="text-button" type="button" :disabled="Boolean(item.deletedAt)" @click="editProfile(item)">
                  编辑
                </button>
                <button class="text-button" type="button" :disabled="Boolean(item.deletedAt)" @click="remove(item)">
                  删除
                </button>
              </template>
              <button
                v-else
                class="text-button"
                type="button"
                :disabled="Boolean(item.deletedAt)"
                :title="item.deletedAt ? '已删除档案不可查看' : '查看档案详情'"
                @click="viewProfile(item)"
              >
                查看
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else-if="loading" class="empty-state">正在加载档案…</p>
      <p v-else class="empty-state">没有符合条件的档案。</p>

      <div v-if="total > pageSize" class="pagination">
        <button class="button button-quiet" type="button" :disabled="page <= 1" @click="goPage(-1)">上一页</button>
        <span>第 {{ page }} / {{ totalPages }} 页</span>
        <button class="button button-quiet" type="button" :disabled="page >= totalPages" @click="goPage(1)">下一页</button>
      </div>
    </section>
  </main>
</template>

<style scoped>
.heading-actions {
  display: flex;
  gap: 10px;
}

.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
}

.filter-bar select,
.filter-bar input[type="number"],
.filter-bar input[type="text"],
.filter-bar input:not([type]) {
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

.filter-bar input:not([type="checkbox"]) {
  width: 130px;
}

.deleted-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #5f6a61;
  font-size: 12px;
}

.profile-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.profile-table th,
.profile-table td {
  padding: 9px 10px;
  border-bottom: 1px solid #edf0ea;
  text-align: left;
  white-space: nowrap;
}

.profile-table th {
  color: #6f7a71;
  font-size: 12px;
  font-weight: 600;
}

.row-deleted {
  color: #98a099;
}

.row-actions {
  display: flex;
  gap: 6px;
}

.readonly-hint {
  color: #9aa39c;
  font-size: 11px;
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

@media (max-width: 700px) {
  .profile-table {
    display: block;
    overflow-x: auto;
  }
}
</style>