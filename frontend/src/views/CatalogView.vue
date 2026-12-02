<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ApiError } from '../api/client'
import { deleteCollege, deleteMajor, listColleges, listMajors } from '../api/catalog'
import { currentUser } from '../auth/session'

const router = useRouter()

const colleges = ref([])
const majors = ref([])
const selectedCollegeId = ref('')
const loading = ref(true)
const busy = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

const isSuperAdmin = computed(() => currentUser.value?.role === 'SUPER_ADMIN')
const selectedCollege = computed(
  () => colleges.value.find((item) => String(item.id) === selectedCollegeId.value) ?? null,
)

async function loadColleges() {
  loading.value = true
  errorMessage.value = ''
  try {
    colleges.value = await listColleges({ includeDisabled: isSuperAdmin.value })
    if (!colleges.value.some((item) => String(item.id) === selectedCollegeId.value)) {
      selectedCollegeId.value = colleges.value[0] ? String(colleges.value[0].id) : ''
    }
    await loadMajors()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '学院资料加载失败。'
  } finally {
    loading.value = false
  }
}

async function loadMajors() {
  if (!selectedCollegeId.value) {
    majors.value = []
    return
  }
  try {
    majors.value = await listMajors({
      collegeId: selectedCollegeId.value,
      includeDisabled: isSuperAdmin.value,
    })
  } catch (error) {
    majors.value = []
    errorMessage.value = error instanceof ApiError ? error.message : '专业资料加载失败。'
  }
}

async function selectCollege(college) {
  selectedCollegeId.value = String(college.id)
  successMessage.value = ''
  await loadMajors()
}

function createCollege() {
  router.push({ name: 'college-create' })
}

function editCollege(college) {
  router.push({ name: 'college-edit', params: { id: college.id } })
}

function createMajor() {
  router.push({ name: 'major-create', query: { collegeId: selectedCollegeId.value } })
}

function editMajor(major) {
  router.push({ name: 'major-edit', params: { id: major.id } })
}

async function removeCollege(college) {
  const confirmed = window.confirm(
    `确定删除学院「${college.collegeName}」吗？如果下面还有专业或学生档案，系统会拒绝删除。`,
  )
  if (!confirmed) {
    return
  }
  busy.value = true
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await deleteCollege(college.id)
    successMessage.value = `学院「${college.collegeName}」已删除。`
    if (selectedCollegeId.value === String(college.id)) {
      selectedCollegeId.value = ''
    }
    await loadColleges()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '删除学院失败。'
  } finally {
    busy.value = false
  }
}

async function removeMajor(major) {
  const confirmed = window.confirm(
    `确定删除专业「${major.majorName}」吗？如果已有学生档案使用该专业，系统会拒绝删除。`,
  )
  if (!confirmed) {
    return
  }
  busy.value = true
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await deleteMajor(major.id)
    successMessage.value = `专业「${major.majorName}」已删除。`
    await loadMajors()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '删除专业失败。'
  } finally {
    busy.value = false
  }
}

onMounted(loadColleges)
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">ACADEMIC DIRECTORY</p>
        <h1>学院与专业</h1>
      </div>
      <div class="heading-actions">
        <button class="button button-quiet" type="button" :disabled="loading" @click="loadColleges">
          {{ loading ? '正在加载' : '刷新' }}
        </button>
        <button v-if="isSuperAdmin" class="button button-primary" type="button" @click="createCollege">
          新增学院
        </button>
      </div>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage" class="notice notice-success" role="status">{{ successMessage }}</p>

    <section class="catalog-grid">
      <div class="form-panel">
        <div class="section-title">
          <h2>学院</h2>
          <span>{{ colleges.length }} 个</span>
        </div>

        <ul v-if="colleges.length" class="catalog-list">
          <li v-for="college in colleges" :key="college.id" class="catalog-row">
            <button
              class="catalog-select"
              type="button"
              :aria-pressed="selectedCollegeId === String(college.id)"
              @click="selectCollege(college)"
            >
              <span class="catalog-name">{{ college.collegeName }}</span>
              <span class="catalog-code">{{ college.collegeCode }}</span>
            </button>
            <span class="state-pill" :class="college.enabled ? 'state-enabled' : 'state-disabled'">
              {{ college.enabled ? '启用' : '停用' }}
            </span>
            <template v-if="isSuperAdmin">
              <button class="text-button" type="button" :disabled="busy" @click="editCollege(college)">
                编辑
              </button>
              <button class="text-button" type="button" :disabled="busy" @click="removeCollege(college)">
                删除
              </button>
            </template>
          </li>
        </ul>
        <p v-else-if="loading" class="empty-state">正在加载学院…</p>
        <p v-else class="empty-state">暂无学院资料</p>
      </div>

      <div class="form-panel">
        <div class="section-title">
          <h2>专业</h2>
          <span v-if="selectedCollege">{{ selectedCollege.collegeName }} · {{ majors.length }} 个</span>
          <span v-else>请先选择学院</span>
        </div>

        <div v-if="isSuperAdmin && selectedCollege" class="major-actions">
          <button class="button button-quiet" type="button" @click="createMajor">在本学院新增专业</button>
        </div>

        <ul v-if="majors.length" class="catalog-list major-list">
          <li v-for="major in majors" :key="major.id" class="catalog-row">
            <div class="catalog-select">
              <span class="catalog-name">{{ major.majorName }}</span>
              <span class="catalog-code">{{ major.majorCode }}</span>
            </div>
            <span class="state-pill" :class="major.enabled ? 'state-enabled' : 'state-disabled'">
              {{ major.enabled ? '启用' : '停用' }}
            </span>
            <template v-if="isSuperAdmin">
              <button class="text-button" type="button" :disabled="busy" @click="editMajor(major)">
                编辑
              </button>
              <button class="text-button" type="button" :disabled="busy" @click="removeMajor(major)">
                删除
              </button>
            </template>
          </li>
        </ul>
        <p v-else-if="selectedCollegeId" class="empty-state">该学院暂无专业</p>
        <p v-else class="empty-state">请先在左侧选择学院</p>
      </div>
    </section>

    <p class="muted-copy catalog-tip">
      删除用于彻底移除；学院下还有专业、学生档案或绑定的管理员账号，或专业下还有学生档案时，系统会拒绝删除并说明原因，此时请改用「停用」。
    </p>
  </main>
</template>

<style scoped>
.heading-actions {
  display: flex;
  gap: 10px;
}

.major-actions {
  margin-bottom: 14px;
}

.major-list {
  margin-top: 4px;
}

.catalog-tip {
  margin-top: 18px;
  font-size: 12px;
}

@media (max-width: 700px) {
  .heading-actions {
    flex-wrap: wrap;
  }
}
</style>