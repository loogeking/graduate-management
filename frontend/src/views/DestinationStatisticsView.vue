<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ApiError, getColleges, getMajors } from '../api/client'
import { getDestinationStatistics } from '../api/statistics'

// 分类统计面向管理员：有效毕业生按学院、专业、毕业年份汇总四类去向。
// 「待确认」不是去向类别，而是「没有当前有效去向」的统计口径。
const colleges = ref([])
const majors = ref([])
const statistics = ref({
  totalStudents: 0,
  summary: { employed: 0, furtherStudy: 0, unemployed: 0, unconfirmed: 0, total: 0 },
  groups: [],
})
const loading = ref(false)
const errorMessage = ref('')

const filters = reactive({
  collegeId: '',
  majorId: '',
  graduationYear: '',
})

const filterMajors = computed(() => majors.value.filter(
  (major) => !filters.collegeId || String(major.collegeId) === String(filters.collegeId),
))
const summary = computed(() => statistics.value.summary)

async function loadCatalog() {
  try {
    const [collegeList, majorList] = await Promise.all([getColleges(), getMajors()])
    colleges.value = collegeList
    majors.value = majorList
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '基础资料加载失败。'
  }
}

async function loadStatistics() {
  loading.value = true
  errorMessage.value = ''
  try {
    statistics.value = await getDestinationStatistics({
      collegeId: filters.collegeId || undefined,
      majorId: filters.majorId || undefined,
      graduationYear: filters.graduationYear || undefined,
    })
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '分类统计加载失败。'
  } finally {
    loading.value = false
  }
}

function search() {
  loadStatistics()
}

function resetFilters() {
  filters.collegeId = ''
  filters.majorId = ''
  filters.graduationYear = ''
  search()
}

onMounted(async () => {
  await loadCatalog()
  await loadStatistics()
})
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">DESTINATION STATISTICS</p>
        <h1>分类统计</h1>
      </div>
      <button class="button button-quiet" type="button" :disabled="loading" @click="loadStatistics">
        {{ loading ? '正在加载' : '刷新' }}
      </button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>

    <section class="form-panel">
      <div class="section-title">
        <h2>去向统计</h2>
        <span>共 {{ statistics.totalStudents }} 名毕业生</span>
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
        <button class="button" type="button" @click="search">查询</button>
        <button class="button button-quiet" type="button" @click="resetFilters">重置</button>
      </div>

      <div class="summary-strip">
        <div class="summary-item">
          <span class="summary-label">就业</span>
          <strong>{{ summary.employed }}</strong>
        </div>
        <div class="summary-item">
          <span class="summary-label">升学</span>
          <strong>{{ summary.furtherStudy }}</strong>
        </div>
        <div class="summary-item">
          <span class="summary-label">待业</span>
          <strong>{{ summary.unemployed }}</strong>
        </div>
        <div class="summary-item">
          <span class="summary-label">待确认</span>
          <strong>{{ summary.unconfirmed }}</strong>
        </div>
        <div class="summary-item summary-total">
          <span class="summary-label">合计</span>
          <strong>{{ summary.total }}</strong>
        </div>
      </div>

      <table v-if="statistics.groups.length" class="stats-table">
        <thead>
          <tr>
            <th>学院</th><th>专业</th><th>毕业年份</th><th>就业</th>
            <th>升学</th><th>待业</th><th>待确认</th><th>合计</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="group in statistics.groups" :key="`${group.collegeId}-${group.majorId}-${group.graduationYear}`">
            <td>{{ group.collegeName }}</td>
            <td>{{ group.majorName }}</td>
            <td>{{ group.graduationYear }}</td>
            <td>{{ group.counts.employed }}</td>
            <td>{{ group.counts.furtherStudy }}</td>
            <td>{{ group.counts.unemployed }}</td>
            <td>{{ group.counts.unconfirmed }}</td>
            <td class="stats-total">{{ group.counts.total }}</td>
          </tr>
        </tbody>
        <tfoot>
          <tr>
            <td>合计</td>
            <td></td>
            <td></td>
            <td>{{ summary.employed }}</td>
            <td>{{ summary.furtherStudy }}</td>
            <td>{{ summary.unemployed }}</td>
            <td>{{ summary.unconfirmed }}</td>
            <td class="stats-total">{{ summary.total }}</td>
          </tr>
        </tfoot>
      </table>
      <p v-else-if="loading" class="empty-state">正在统计…</p>
      <p v-else class="empty-state">没有符合条件的毕业生。</p>

      <p class="table-hint">
        统计口径：只统计档案有效且已到毕业日期的学生；毕业年份取毕业日期的年份，不是入学届。
        「待确认」表示该生没有当前有效去向：从未审核通过，或当前去向已被逻辑删除。
        四类之和应等于合计，也等于有效毕业生总数。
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

.summary-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 18px;
}

.summary-item {
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 110px;
  padding: 10px 14px;
  border: 1px solid #e6ebe4;
  border-radius: 6px;
  background: #fafbf9;
}

.summary-label {
  color: #6f7a71;
  font-size: 12px;
}

.summary-item strong {
  color: #242c27;
  font-size: 20px;
  font-weight: 600;
}

.summary-total {
  border-color: #cfd9d0;
  background: #f2f6f1;
}

.stats-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.stats-table th,
.stats-table td {
  padding: 9px 10px;
  border-bottom: 1px solid #edf0ea;
  text-align: left;
  white-space: nowrap;
}

.stats-table th {
  color: #6f7a71;
  font-size: 12px;
  font-weight: 600;
}

.stats-table tfoot td {
  border-top: 2px solid #e2e8e0;
  border-bottom: 0;
  font-weight: 600;
}

.stats-table th:nth-child(n + 4),
.stats-table td:nth-child(n + 4) {
  text-align: right;
}

.stats-total {
  color: #396548;
}

.table-hint {
  margin: 14px 0 0;
  color: #8b948d;
  font-size: 12px;
  line-height: 1.7;
}

@media (max-width: 900px) {
  .stats-table {
    display: block;
    overflow-x: auto;
  }
}
</style>
