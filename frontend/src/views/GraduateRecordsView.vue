<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ApiError, getColleges, getMajors } from '../api/client'
import { listGraduateRecords } from '../api/graduateRecords'
import { DESTINATION_TYPES, destinationTypeLabel } from '../constants/destination'
import { formatProvinceCity } from '../constants/chinaRegions'

// 综合查询面向管理员，读取全校有效档案并关联当前有效去向。
// 「待确认」不是真实去向类别，而是「没有当前有效去向」的展示口径。
const DESTINATION_FILTERS = [
  ...DESTINATION_TYPES,
  { value: 'UNCONFIRMED', label: '待确认（无当前去向）' },
]

const colleges = ref([])
const majors = ref([])
const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const errorMessage = ref('')

const filters = reactive({
  collegeId: '',
  majorId: '',
  graduationYear: '',
  destinationType: '',
  keyword: '',
})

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

async function loadRecords() {
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await listGraduateRecords({
      page: page.value,
      pageSize: pageSize.value,
      collegeId: filters.collegeId || undefined,
      majorId: filters.majorId || undefined,
      graduationYear: filters.graduationYear || undefined,
      destinationType: filters.destinationType || undefined,
      keyword: filters.keyword.trim() || undefined,
    })
    items.value = result.items
    total.value = result.total
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '毕业生综合查询加载失败。'
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadRecords()
}

function resetFilters() {
  filters.collegeId = ''
  filters.majorId = ''
  filters.graduationYear = ''
  filters.destinationType = ''
  filters.keyword = ''
  search()
}

function goPage(delta) {
  const next = page.value + delta
  if (next < 1 || next > totalPages.value) {
    return
  }
  page.value = next
  loadRecords()
}

onMounted(async () => {
  await loadCatalog()
  await loadRecords()
})
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">GRADUATE RECORDS</p>
        <h1>全校综合查询</h1>
      </div>
      <button class="button button-quiet" type="button" :disabled="loading" @click="loadRecords">
        {{ loading ? '正在加载' : '刷新列表' }}
      </button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>

    <section class="form-panel">
      <div class="section-title">
        <h2>毕业生去向台账</h2>
        <span>共 {{ total }} 人</span>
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
        <input
          v-model="filters.graduationYear"
          type="number"
          min="1900"
          max="2100"
          placeholder="毕业年份"
          @keyup.enter="search"
        >
        <select v-model="filters.destinationType" @change="search()">
          <option value="">全部去向</option>
          <option v-for="item in DESTINATION_FILTERS" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
        <input v-model="filters.keyword" placeholder="学号或姓名" @keyup.enter="search">
        <button class="button" type="button" @click="search">查询</button>
        <button class="button button-quiet" type="button" @click="resetFilters">重置</button>
      </div>

      <table v-if="items.length" class="record-table">
        <thead>
          <tr>
            <th>学号</th><th>姓名</th><th>学院</th><th>专业</th>
            <th>毕业年份</th><th>当前去向</th><th>单位 / 院校</th>
            <th>升学专业</th><th>省市</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.studentProfileId" :class="{ 'row-unconfirmed': !item.hasCurrentDestination }">
            <td>{{ item.studentNo }}</td>
            <td>{{ item.studentName }}</td>
            <td>{{ item.collegeName }}</td>
            <td>{{ item.majorName }}</td>
            <td>{{ item.graduationYear }}</td>
            <td>
              <span v-if="item.hasCurrentDestination" class="state-pill state-enabled">
                {{ destinationTypeLabel(item.destinationType) }}
              </span>
              <span v-else class="state-pill state-pending">待确认</span>
            </td>
            <td>{{ item.employerOrSchool || '—' }}</td>
            <td>{{ item.studyMajor || '—' }}</td>
            <td>{{ formatProvinceCity(item.locationProvince, item.locationCity) || '—' }}</td>
          </tr>
        </tbody>
      </table>
      <p v-else-if="loading" class="empty-state">正在加载毕业生去向…</p>
      <p v-else class="empty-state">没有符合条件的毕业生。</p>

      <div v-if="total > pageSize" class="pagination">
        <button class="button button-quiet" type="button" :disabled="page <= 1" @click="goPage(-1)">上一页</button>
        <span>第 {{ page }} / {{ totalPages }} 页</span>
        <button class="button button-quiet" type="button" :disabled="page >= totalPages" @click="goPage(1)">下一页</button>
      </div>

      <p class="table-hint">
        「待确认」表示该生已到毕业日期但还没有当前有效去向：从未审核通过，或当前去向已被逻辑删除。
        尚未毕业的学生不出现在本页，与分类统计的口径一致。
      </p>
    </section>
  </main>
</template>

<style scoped>
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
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

.record-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.record-table th,
.record-table td {
  padding: 9px 10px;
  border-bottom: 1px solid #edf0ea;
  text-align: left;
  white-space: nowrap;
}

.record-table th {
  color: #6f7a71;
  font-size: 12px;
  font-weight: 600;
}

.state-pending {
  background: #fbf2e2;
  color: #8a5f21;
}

.row-unconfirmed {
  color: #7c857e;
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

.table-hint {
  margin: 14px 0 0;
  color: #8b948d;
  font-size: 12px;
  line-height: 1.7;
}

@media (max-width: 900px) {
  .record-table {
    display: block;
    overflow-x: auto;
  }
}
</style>
