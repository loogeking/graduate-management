<script setup>
import { computed, onMounted, ref } from 'vue'
import { ApiError, createCollege, createMajor, getColleges, getMajors, updateCollege, updateMajor } from '../api/client'
import { currentUser } from '../auth/session'

const colleges = ref([])
const majors = ref([])
const selectedCollegeId = ref('')
const loading = ref(true)
const submitting = ref(false)
const errorMessage = ref('')
const successMessage = ref('')
const collegeCode = ref('')
const collegeName = ref('')
const majorCode = ref('')
const majorName = ref('')
const isSuperAdmin = computed(() => currentUser.value?.role === 'SUPER_ADMIN')

async function loadCatalog() {
  loading.value = true
  errorMessage.value = ''
  try {
    colleges.value = await getColleges({ includeDisabled: isSuperAdmin.value })
    if (!colleges.value.some((college) => String(college.id) === selectedCollegeId.value)) {
      selectedCollegeId.value = colleges.value[0] ? String(colleges.value[0].id) : ''
    }
    await loadMajors()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '基础资料加载失败。'
  } finally {
    loading.value = false
  }
}

async function loadMajors() {
  majors.value = selectedCollegeId.value
    ? await getMajors({ collegeId: selectedCollegeId.value, includeDisabled: isSuperAdmin.value })
    : []
}

async function submitCollege() {
  submitting.value = true
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await createCollege({ collegeCode: collegeCode.value.trim(), collegeName: collegeName.value.trim() })
    collegeCode.value = ''
    collegeName.value = ''
    successMessage.value = '学院已创建。'
    await loadCatalog()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '创建学院失败。'
  } finally {
    submitting.value = false
  }
}

async function submitMajor() {
  submitting.value = true
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await createMajor({
      majorCode: majorCode.value.trim(),
      majorName: majorName.value.trim(),
      collegeId: Number(selectedCollegeId.value),
    })
    majorCode.value = ''
    majorName.value = ''
    successMessage.value = '专业已创建。'
    await loadMajors()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '创建专业失败。'
  } finally {
    submitting.value = false
  }
}

async function toggleCollege(college) {
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await updateCollege(college.id, { enabled: !college.enabled })
    successMessage.value = `学院已${college.enabled ? '停用' : '启用'}。`
    await loadCatalog()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '更新学院状态失败。'
  }
}

async function toggleMajor(major) {
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await updateMajor(major.id, { enabled: !major.enabled })
    successMessage.value = `专业已${major.enabled ? '停用' : '启用'}。`
    await loadMajors()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '更新专业状态失败。'
  }
}

onMounted(loadCatalog)
</script>

<template>
  <main class="main-content catalog-page">
    <section class="page-heading">
      <div>
        <p class="eyebrow">ACADEMIC DIRECTORY</p>
        <h1>学院与专业</h1>
      </div>
      <button class="button button-quiet" type="button" :disabled="loading" @click="loadCatalog">
        {{ loading ? '正在加载' : '刷新列表' }}
      </button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage" class="notice notice-success" role="status">{{ successMessage }}</p>

    <section class="catalog-grid">
      <div class="form-panel">
        <div class="section-title"><h2>学院</h2><span>{{ colleges.length }} 个</span></div>
        <ul v-if="colleges.length" class="catalog-list">
          <li v-for="college in colleges" :key="college.id" class="catalog-row">
            <button class="catalog-select" type="button" :aria-pressed="selectedCollegeId === String(college.id)" @click="selectedCollegeId = String(college.id); loadMajors()">
              <span class="catalog-name">{{ college.collegeName }}</span>
              <span class="catalog-code">{{ college.collegeCode }}</span>
            </button>
            <span class="state-pill" :class="college.enabled ? 'state-enabled' : 'state-disabled'">
              {{ college.enabled ? '启用' : '停用' }}
            </span>
            <button v-if="isSuperAdmin" class="text-button" type="button" @click="toggleCollege(college)">
              {{ college.enabled ? '停用' : '启用' }}
            </button>
          </li>
        </ul>
        <p v-else class="empty-state">暂无学院资料</p>

        <form v-if="isSuperAdmin" class="form-stack compact-form" @submit.prevent="submitCollege">
          <h3>新增学院</h3>
          <label class="field"><span>学院编号</span><input v-model="collegeCode" maxlength="32" required></label>
          <label class="field"><span>学院名称</span><input v-model="collegeName" maxlength="100" required></label>
          <button class="button button-primary" type="submit" :disabled="submitting">创建学院</button>
        </form>
      </div>

      <div class="form-panel">
        <div class="section-title">
          <h2>专业</h2>
          <select v-model="selectedCollegeId" aria-label="选择学院" @change="loadMajors">
            <option v-for="college in colleges" :key="college.id" :value="String(college.id)">{{ college.collegeName }}</option>
          </select>
        </div>
        <ul v-if="majors.length" class="catalog-list">
          <li v-for="major in majors" :key="major.id" class="catalog-row">
            <div class="catalog-select">
              <span class="catalog-name">{{ major.majorName }}</span>
              <span class="catalog-code">{{ major.majorCode }}</span>
            </div>
            <span class="state-pill" :class="major.enabled ? 'state-enabled' : 'state-disabled'">
              {{ major.enabled ? '启用' : '停用' }}
            </span>
            <button v-if="isSuperAdmin" class="text-button" type="button" @click="toggleMajor(major)">
              {{ major.enabled ? '停用' : '启用' }}
            </button>
          </li>
        </ul>
        <p v-else class="empty-state">{{ selectedCollegeId ? '该学院暂无专业资料' : '请先创建学院' }}</p>

        <form v-if="isSuperAdmin && selectedCollegeId" class="form-stack compact-form" @submit.prevent="submitMajor">
          <h3>新增专业</h3>
          <label class="field"><span>专业编号</span><input v-model="majorCode" maxlength="32" required></label>
          <label class="field"><span>专业名称</span><input v-model="majorName" maxlength="100" required></label>
          <button class="button button-primary" type="submit" :disabled="submitting">创建专业</button>
        </form>
      </div>
    </section>
  </main>
</template>
