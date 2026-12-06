<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ApiError } from '../api/client'
import { getAlumniCircleFilters, listAlumniCircle } from '../api/alumni'
import { DESTINATION_TYPES, destinationTypeLabel } from '../constants/destination'

// 校友圈面向学生：只展示已到毕业日期、且已有当前有效去向的校友。
// 「待确认」（已毕业但没有当前去向）只出现在管理员的统计报表里，不进入本页。
const colleges = ref([])
const majors = ref([])
const graduationYears = ref([])
const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const errorMessage = ref('')

// 保留 2 条/页：验收时要把同一组拆到多页，确认阈值仍按全量人数计算（D-06）。
const PAGE_SIZE_OPTIONS = [2, 5, 10, 20]

const filters = reactive({
  collegeId: '',
  majorId: '',
  graduationYear: '',
  destinationType: '',
})

const filterMajors = computed(() => majors.value.filter(
  (major) => !filters.collegeId || String(major.collegeId) === String(filters.collegeId),
))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

// 就业和升学必须填写单位/院校，拿到空值就说明本组人数不足、已被脱敏。
// 待业本身就没有单位，属于正常空值。
function isMasked(item) {
  return item.destinationType !== 'UNEMPLOYED' && !item.employerOrSchool
}

async function loadFilters() {
  try {
    const result = await getAlumniCircleFilters()
    colleges.value = result.colleges
    majors.value = result.majors
    graduationYears.value = result.graduationYears
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '筛选选项加载失败。'
  }
}

async function loadAlumni() {
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await listAlumniCircle({
      page: page.value,
      pageSize: pageSize.value,
      collegeId: filters.collegeId || undefined,
      majorId: filters.majorId || undefined,
      graduationYear: filters.graduationYear || undefined,
      destinationType: filters.destinationType || undefined,
    })
    items.value = result.items
    total.value = result.total
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '校友圈加载失败。'
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadAlumni()
}

function resetFilters() {
  filters.collegeId = ''
  filters.majorId = ''
  filters.graduationYear = ''
  filters.destinationType = ''
  search()
}

function goPage(delta) {
  const next = page.value + delta
  if (next < 1 || next > totalPages.value) {
    return
  }
  page.value = next
  loadAlumni()
}

onMounted(async () => {
  await loadFilters()
  await loadAlumni()
})
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">ALUMNI CIRCLE</p>
        <h1>校友圈</h1>
      </div>
      <button class="button button-quiet" type="button" :disabled="loading" @click="loadAlumni">
        {{ loading ? '正在加载' : '刷新' }}
      </button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>

    <section class="form-panel">
      <div class="section-title">
        <h2>同届去向</h2>
        <span>共 {{ total }} 人</span>
      </div>

      <div class="filter-bar">
        <select v-model="filters.collegeId" @change="filters.majorId = ''; search()">
          <option value="">全部学院</option>
          <option v-for="college in colleges" :key="college.collegeId" :value="String(college.collegeId)">
            {{ college.collegeName }}
          </option>
        </select>
        <select v-model="filters.majorId" @change="search()">
          <option value="">全部专业</option>
          <option v-for="major in filterMajors" :key="major.majorId" :value="String(major.majorId)">
            {{ major.majorName }}
          </option>
        </select>
        <select v-model="filters.graduationYear" @change="search()">
          <option value="">全部毕业年份</option>
          <option v-for="year in graduationYears" :key="year" :value="String(year)">
            {{ year }} 年
          </option>
        </select>
        <select v-model="filters.destinationType" @change="search()">
          <option value="">全部去向</option>
          <option v-for="item in DESTINATION_TYPES" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
        <select v-model.number="pageSize" @change="search()">
          <option v-for="size in PAGE_SIZE_OPTIONS" :key="size" :value="size">
            每页 {{ size }} 条
          </option>
        </select>
        <button class="button button-quiet" type="button" @click="resetFilters">重置</button>
      </div>

      <table v-if="items.length" class="alumni-table">
        <thead>
          <tr>
            <th>毕业年份</th><th>学院</th><th>专业</th><th>去向</th>
            <th>单位 / 院校</th><th>升学专业</th><th>省市</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(item, index) in items" :key="index">
            <td>{{ item.graduationYear }}</td>
            <td>{{ item.collegeName }}</td>
            <td>{{ item.majorName }}</td>
            <td>
              <span class="state-pill state-enabled">{{ destinationTypeLabel(item.destinationType) }}</span>
            </td>
            <td>
              <span v-if="isMasked(item)" class="masked-value">已脱敏</span>
              <template v-else>{{ item.employerOrSchool || '—' }}</template>
            </td>
            <td>
              <span v-if="isMasked(item)" class="masked-value">已脱敏</span>
              <template v-else>{{ item.studyMajor || '—' }}</template>
            </td>
            <td>{{ [item.locationProvince, item.locationCity].filter(Boolean).join(' ') || '—' }}</td>
          </tr>
        </tbody>
      </table>
      <p v-else-if="loading" class="empty-state">正在加载校友圈…</p>
      <p v-else class="empty-state">没有符合条件的校友。</p>

      <div v-if="total > pageSize" class="pagination">
        <button class="button button-quiet" type="button" :disabled="page <= 1" @click="goPage(-1)">上一页</button>
        <span>第 {{ page }} / {{ totalPages }} 页</span>
        <button class="button button-quiet" type="button" :disabled="page >= totalPages" @click="goPage(1)">下一页</button>
      </div>

      <p class="table-hint">
        同一学院、同一专业、同一毕业年份、同一去向类别的校友不足 5 人时，
        单位/院校与升学专业会显示为「已脱敏」；每页显示条数不影响这个人数判断。
        本页不显示姓名、学号和联系方式。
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

.filter-bar select {
  min-height: 38px;
  min-width: 150px;
  padding: 6px 10px;
  border: 1px solid #d8ded6;
  border-radius: 5px;
  background: #fff;
  color: #242c27;
  font: inherit;
  font-size: 13px;
}

.alumni-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.alumni-table th,
.alumni-table td {
  padding: 9px 10px;
  border-bottom: 1px solid #edf0ea;
  text-align: left;
  white-space: nowrap;
}

.alumni-table th {
  color: #6f7a71;
  font-size: 12px;
  font-weight: 600;
}

.masked-value {
  color: #9aa39c;
  font-size: 12px;
  font-style: italic;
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
  .alumni-table {
    display: block;
    overflow-x: auto;
  }
}
</style>
