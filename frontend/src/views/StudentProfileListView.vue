<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ApiError, getColleges, getMajors } from '../api/client'
import {
  createStudentProfile,
  deleteStudentProfile,
  listStudentProfiles,
  updateStudentProfile,
} from '../api/studentProfile'

const colleges = ref([])
const majors = ref([])
const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const submitting = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

const filters = reactive({
  collegeId: '',
  majorId: '',
  admissionYear: '',
  keyword: '',
})

const editingId = ref(null)
const form = reactive({
  studentNo: '',
  studentName: '',
  gender: '男',
  ethnicity: '汉族',
  nativePlace: '',
  politicalStatus: '共青团员',
  collegeId: '',
  majorId: '',
  admissionYear: 2022,
  graduationDate: '',
  initialPassword: '',
})

const filterMajors = computed(() => majors.value.filter(
  (major) => !filters.collegeId || String(major.collegeId) === String(filters.collegeId),
))
const formMajors = computed(() => majors.value.filter(
  (major) => !form.collegeId || String(major.collegeId) === String(form.collegeId),
))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const isEditing = computed(() => editingId.value !== null)

async function loadCatalog() {
  try {
    const [collegeList, majorList] = await Promise.all([getColleges(), getMajors()])
    colleges.value = collegeList
    majors.value = majorList
    if (!form.collegeId && collegeList.length) {
      form.collegeId = String(collegeList[0].id)
    }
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

function resetForm() {
  editingId.value = null
  form.studentNo = ''
  form.studentName = ''
  form.gender = '男'
  form.ethnicity = '汉族'
  form.nativePlace = ''
  form.politicalStatus = '共青团员'
  form.collegeId = colleges.value[0] ? String(colleges.value[0].id) : ''
  form.majorId = ''
  form.admissionYear = 2022
  form.graduationDate = ''
  form.initialPassword = ''
}

function startEdit(item) {
  editingId.value = item.id
  form.studentNo = item.studentNo
  form.studentName = item.studentName
  form.gender = item.gender
  form.ethnicity = item.ethnicity
  form.nativePlace = item.nativePlace
  form.politicalStatus = item.politicalStatus
  form.collegeId = String(item.collegeId)
  form.majorId = String(item.majorId)
  form.admissionYear = item.admissionYear
  form.graduationDate = item.graduationDate
  form.initialPassword = ''
  errorMessage.value = ''
  successMessage.value = ''
}

async function submit() {
  errorMessage.value = ''
  successMessage.value = ''

  if (!form.studentName.trim() || !form.nativePlace.trim()
    || !form.collegeId || !form.majorId || !form.graduationDate) {
    errorMessage.value = '请填写姓名、籍贯、学院、专业和毕业日期。'
    return
  }
  if (!isEditing.value && (!form.studentNo.trim() || !form.initialPassword)) {
    errorMessage.value = '新增档案需要填写学号和初始密码。'
    return
  }

  submitting.value = true
  try {
    if (isEditing.value) {
      await updateStudentProfile(editingId.value, {
        studentName: form.studentName.trim(),
        gender: form.gender,
        ethnicity: form.ethnicity,
        nativePlace: form.nativePlace.trim(),
        politicalStatus: form.politicalStatus,
        collegeId: Number(form.collegeId),
        majorId: Number(form.majorId),
        admissionYear: Number(form.admissionYear),
        graduationDate: form.graduationDate,
      })
      successMessage.value = `已更新学号 ${form.studentNo} 的档案。`
    } else {
      await createStudentProfile({
        studentNo: form.studentNo.trim(),
        studentName: form.studentName.trim(),
        gender: form.gender,
        ethnicity: form.ethnicity,
        nativePlace: form.nativePlace.trim(),
        politicalStatus: form.politicalStatus,
        collegeId: Number(form.collegeId),
        majorId: Number(form.majorId),
        admissionYear: Number(form.admissionYear),
        graduationDate: form.graduationDate,
        initialPassword: form.initialPassword,
      })
      successMessage.value = `已创建学号 ${form.studentNo.trim()} 的档案，学生可用该密码登录。`
      page.value = 1
    }
    resetForm()
    await loadProfiles()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '保存失败，请稍后重试。'
  } finally {
    submitting.value = false
  }
}

async function remove(item) {
  const confirmed = window.confirm(
    `确定逻辑删除 ${item.studentName}（${item.studentNo}）的档案吗？删除后对应账号会被停用。`,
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

onMounted(async () => {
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
      <button class="button button-quiet" type="button" :disabled="loading" @click="loadProfiles">
        {{ loading ? '正在加载' : '刷新列表' }}
      </button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage" class="notice notice-success" role="status">{{ successMessage }}</p>

    <section class="form-panel">
      <div class="section-title">
        <h2>{{ isEditing ? '编辑档案' : '新增档案' }}</h2>
        <span v-if="isEditing">学号不可修改</span>
      </div>

      <div class="profile-form">
        <label class="field">
          <span>学号</span>
          <input v-model="form.studentNo" :disabled="isEditing" maxlength="20" placeholder="8-20 位数字">
        </label>
        <label class="field">
          <span>姓名</span>
          <input v-model="form.studentName" maxlength="100">
        </label>
        <label class="field">
          <span>性别</span>
          <input v-model="form.gender" maxlength="20">
        </label>
        <label class="field">
          <span>民族</span>
          <input v-model="form.ethnicity" maxlength="50">
        </label>
        <label class="field">
          <span>籍贯</span>
          <input v-model="form.nativePlace" maxlength="100">
        </label>
        <label class="field">
          <span>政治面貌</span>
          <input v-model="form.politicalStatus" maxlength="50">
        </label>
        <label class="field">
          <span>学院</span>
          <select v-model="form.collegeId" @change="form.majorId = ''">
            <option value="">请选择学院</option>
            <option v-for="college in colleges" :key="college.id" :value="String(college.id)">
              {{ college.collegeName }}
            </option>
          </select>
        </label>
        <label class="field">
          <span>专业</span>
          <select v-model="form.majorId" :disabled="!form.collegeId">
            <option value="">请选择专业</option>
            <option v-for="major in formMajors" :key="major.id" :value="String(major.id)">
              {{ major.majorName }}
            </option>
          </select>
        </label>
        <label class="field">
          <span>入学届</span>
          <input v-model="form.admissionYear" type="number" min="1900" max="2100" step="1">
        </label>
        <label class="field">
          <span>毕业日期</span>
          <input v-model="form.graduationDate" type="date">
        </label>
        <label v-if="!isEditing" class="field">
          <span>初始密码</span>
          <input v-model="form.initialPassword" maxlength="20" placeholder="8-20 位，含大小写/数字/符号至少三类">
        </label>
      </div>

      <div class="form-actions">
        <button class="button button-primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '正在保存' : (isEditing ? '保存修改' : '创建档案') }}
        </button>
        <button v-if="isEditing" class="button" type="button" @click="resetForm">取消编辑</button>
        <button v-else class="button" type="button" @click="resetForm">重置表单</button>
      </div>
    </section>

    <section class="form-panel list-panel">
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
      </div>

      <table v-if="items.length" class="profile-table">
        <thead>
          <tr>
            <th>学号</th><th>姓名</th><th>学院</th><th>专业</th>
            <th>入学届</th><th>毕业日期</th><th>账号</th><th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.id">
            <td>{{ item.studentNo }}</td>
            <td>{{ item.studentName }}</td>
            <td>{{ item.collegeName }}</td>
            <td>{{ item.majorName }}</td>
            <td>{{ item.admissionYear }}</td>
            <td>{{ item.graduationDate }}</td>
            <td>
              <span class="state-pill" :class="item.accountEnabled ? 'state-enabled' : 'state-disabled'">
                {{ item.accountEnabled ? '启用' : '停用' }}
              </span>
            </td>
            <td class="row-actions">
              <button class="text-button" type="button" @click="startEdit(item)">编辑</button>
              <button class="text-button" type="button" @click="remove(item)">删除</button>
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
.profile-form {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px 18px;
}

.form-actions {
  display: flex;
  gap: 12px;
  margin-top: 22px;
  padding-top: 18px;
  border-top: 1px solid #edf0ea;
}

.list-panel {
  margin-top: 22px;
}

.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 16px;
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
  width: 130px;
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

.row-actions {
  display: flex;
  gap: 6px;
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

@media (max-width: 900px) {
  .profile-form {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 700px) {
  .profile-form {
    grid-template-columns: 1fr;
  }

  .profile-table {
    display: block;
    overflow-x: auto;
  }
}
</style>