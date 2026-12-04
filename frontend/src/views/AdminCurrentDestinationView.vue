<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '../api/client'
import {
  createAdminCurrentDestination,
  deleteAdminCurrentDestination,
  getAdminCurrentDestination,
  updateAdminCurrentDestination,
} from '../api/destination'
import { getStudentProfile } from '../api/studentProfile'
import { currentUser } from '../auth/session'
import { DESTINATION_TYPES, destinationTypeLabel } from '../constants/destination'

const route = useRoute()
const router = useRouter()
const studentId = Number(route.params.id)

const profile = ref(null)
const current = ref(null)
const loading = ref(true)
const saving = ref(false)
const deleting = ref(false)
const hasPending = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

const form = reactive({
  destinationType: 'EMPLOYED',
  employerOrSchool: '',
  studyMajor: '',
  employmentDate: '',
  enrollmentDate: '',
})

const isSuperAdmin = computed(() => currentUser.value?.role === 'SUPER_ADMIN')
const canWrite = computed(() => {
  if (!profile.value || hasPending.value) {
    return false
  }
  if (isSuperAdmin.value) {
    return true
  }
  return String(profile.value.collegeId) === String(currentUser.value?.collegeId ?? '')
})

const formIssue = computed(() => {
  if (hasPending.value) {
    return '该学生存在待审核的去向申请，暂不能直接维护当前去向，请先完成审核。'
  }
  if (!canWrite.value) {
    return '只能维护本学院学生的当前去向，当前页面为只读。'
  }
  if (form.destinationType === 'EMPLOYED' && !form.employerOrSchool.trim()) {
    return '就业必须填写就业单位。'
  }
  if (form.destinationType === 'FURTHER_STUDY') {
    if (!form.employerOrSchool.trim()) {
      return '升学必须填写升学院校。'
    }
    if (!form.studyMajor.trim()) {
      return '升学必须填写升学专业。'
    }
  }
  return ''
})

const canSave = computed(() => !formIssue.value && !saving.value && !deleting.value)

function describeError(error, fallback) {
  return error instanceof ApiError ? error.message : fallback
}

function fillForm(destination) {
  if (!destination) {
    form.destinationType = 'EMPLOYED'
    form.employerOrSchool = ''
    form.studyMajor = ''
    form.employmentDate = ''
    form.enrollmentDate = ''
    return
  }
  form.destinationType = destination.destinationType
  form.employerOrSchool = destination.employerOrSchool || ''
  form.studyMajor = destination.studyMajor || ''
  form.employmentDate = destination.employmentDate || ''
  form.enrollmentDate = destination.enrollmentDate || ''
}

function buildPayload() {
  return {
    destinationType: form.destinationType,
    employerOrSchool: form.employerOrSchool.trim() || null,
    studyMajor: form.destinationType === 'FURTHER_STUDY' ? form.studyMajor.trim() || null : null,
    employmentDate: form.destinationType === 'EMPLOYED' ? form.employmentDate || null : null,
    enrollmentDate: form.destinationType === 'FURTHER_STUDY' ? form.enrollmentDate || null : null,
  }
}

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    profile.value = await getStudentProfile(studentId)
    await refreshState()
    fillForm(current.value)
  } catch (error) {
    errorMessage.value = describeError(error, '学生信息加载失败，请检查档案是否存在。')
  } finally {
    loading.value = false
  }
}

async function refreshState() {
  const state = await getAdminCurrentDestination(studentId)
  current.value = state?.currentDestination ?? null
  hasPending.value = state?.hasPendingSubmission === true
}

async function save() {
  if (!canSave.value) {
    return
  }
  saving.value = true
  errorMessage.value = ''
  successMessage.value = ''
  try {
    if (current.value) {
      current.value = await updateAdminCurrentDestination(studentId, buildPayload())
      successMessage.value = '当前去向已更新。'
    } else {
      current.value = await createAdminCurrentDestination(studentId, buildPayload())
      successMessage.value = '当前去向已新增。'
    }
  } catch (error) {
    errorMessage.value = describeError(error, '保存失败，请稍后重试。')
    if (error instanceof ApiError && error.status === 409) {
      await refreshState()
    }
  } finally {
    saving.value = false
  }
}

async function removeCurrent() {
  if (!current.value || deleting.value) {
    return
  }
  const confirmed = window.confirm(
    `确定逻辑删除 ${profile.value.studentName}（${profile.value.studentNo}）的当前去向吗？删除后学生将暂时没有当前有效去向。`,
  )
  if (!confirmed) {
    return
  }
  deleting.value = true
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await deleteAdminCurrentDestination(studentId)
    current.value = null
    fillForm(null)
    successMessage.value = '当前去向已逻辑删除。'
  } catch (error) {
    errorMessage.value = describeError(error, '删除失败，请稍后重试。')
  } finally {
    deleting.value = false
  }
}

function backToProfiles() {
  router.push({ name: 'students' })
}

onMounted(load)
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">CURRENT DESTINATION</p>
        <h1>当前去向维护</h1>
      </div>
      <div class="heading-actions">
        <button class="button button-quiet" type="button" @click="backToProfiles">返回档案列表</button>
        <button class="button button-quiet" type="button" :disabled="loading" @click="load">
          {{ loading ? '正在加载' : '刷新' }}
        </button>
      </div>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage" class="notice notice-success" role="status">{{ successMessage }}</p>

    <p v-if="loading" class="empty-state">正在加载学生档案…</p>

    <template v-else-if="profile">
      <section class="form-panel">
        <div class="section-title">
          <h2>{{ profile.studentName }}（{{ profile.studentNo }}）</h2>
          <span>{{ profile.collegeName }} · {{ profile.majorName }} · 毕业日期 {{ profile.graduationDate }}</span>
        </div>
        <p v-if="hasPending" class="notice notice-error" role="alert">
          该学生存在待审核的去向申请，暂不能直接维护当前去向；请先在「去向审核」处理该申请。
        </p>
        <p v-else-if="!canWrite" class="notice notice-error" role="alert">
          该学生属于其他学院，当前账号只能查看，不能维护。
        </p>

        <template v-if="current">
          <h3 class="sub-title">当前有效去向</h3>
          <dl class="service-details">
            <div><dt>去向类别</dt><dd>{{ destinationTypeLabel(current.destinationType) }}</dd></div>
            <div>
              <dt>{{ current.destinationType === 'FURTHER_STUDY' ? '升学院校' : '就业单位' }}</dt>
              <dd>{{ current.employerOrSchool || '—' }}</dd>
            </div>
            <div v-if="current.studyMajor"><dt>升学专业</dt><dd>{{ current.studyMajor }}</dd></div>
            <div v-if="current.employmentDate"><dt>就业日期</dt><dd>{{ current.employmentDate }}</dd></div>
            <div v-if="current.enrollmentDate"><dt>入学日期</dt><dd>{{ current.enrollmentDate }}</dd></div>
            <div><dt>来源申请</dt><dd>{{ current.sourceSubmissionId ? `#${current.sourceSubmissionId}` : '管理员直接维护' }}</dd></div>
            <div><dt>最近更新</dt><dd>{{ current.updatedAt ? current.updatedAt.replace('T', ' ').slice(0, 16) : '—' }}</dd></div>
          </dl>
        </template>
        <p v-else class="empty-state">该学生暂无当前有效去向。</p>
      </section>

      <section class="form-panel">
        <div class="section-title">
          <h2>{{ current ? '修改当前去向' : '新增当前去向' }}</h2>
          <span>管理员直接维护</span>
        </div>

        <p v-if="formIssue" class="notice notice-info">{{ formIssue }}</p>

        <div class="destination-form">
          <label class="field">
            <span>去向类别</span>
            <select v-model="form.destinationType" :disabled="!canWrite">
              <option v-for="type in DESTINATION_TYPES" :key="type.value" :value="type.value">
                {{ type.label }}
              </option>
            </select>
          </label>

          <label v-if="form.destinationType !== 'UNEMPLOYED'" class="field">
            <span>{{ form.destinationType === 'FURTHER_STUDY' ? '升学院校' : '就业单位' }}</span>
            <input
              v-model="form.employerOrSchool"
              type="text"
              maxlength="200"
              :disabled="!canWrite"
              placeholder="例如：示例大学 / 示例科技公司"
            >
          </label>

          <label v-if="form.destinationType === 'FURTHER_STUDY'" class="field">
            <span>升学专业</span>
            <input v-model="form.studyMajor" type="text" maxlength="100" :disabled="!canWrite" placeholder="例如：软件工程">
          </label>

          <label v-if="form.destinationType === 'EMPLOYED'" class="field">
            <span>就业日期（可选）</span>
            <input v-model="form.employmentDate" type="date" :disabled="!canWrite">
          </label>

          <label v-if="form.destinationType === 'FURTHER_STUDY'" class="field">
            <span>入学日期（可选）</span>
            <input v-model="form.enrollmentDate" type="date" :disabled="!canWrite">
          </label>
        </div>

        <p class="muted-copy hint">
          保存后立即生效；逻辑删除只写 deleted_at，学生档案和历史申请保留。每次维护都会写入审计（操作人、类型、前后内容、时间）。
        </p>

        <div class="form-actions">
          <button class="button button-primary" type="button" :disabled="!canSave" @click="save">
            {{ saving ? '正在保存' : (current ? '保存修改' : '新增去向') }}
          </button>
          <button
            v-if="current"
            class="button button-danger"
            type="button"
            :disabled="!canWrite || deleting"
            @click="removeCurrent"
          >
            {{ deleting ? '正在删除' : '逻辑删除当前去向' }}
          </button>
        </div>
      </section>
    </template>
  </main>
</template>

<style scoped>
.heading-actions {
  display: flex;
  gap: 10px;
}

.sub-title {
  margin: 18px 0 0;
  font-size: 14px;
  color: #3a463c;
}

.destination-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px 20px;
  margin-top: 8px;
}

.form-actions {
  display: flex;
  gap: 12px;
  margin-top: 20px;
}

.button-danger {
  border-color: #e2c3bd;
  background: #fff6f4;
  color: #a33a2a;
}

.button-danger:hover:not(:disabled) {
  border-color: #c98d81;
}

.notice-info {
  border-color: #d7e3d0;
  background: #f4f8f1;
  color: #4a5b45;
}

.hint {
  margin-top: 16px;
  font-size: 12px;
}

@media (max-width: 760px) {
  .destination-form {
    grid-template-columns: 1fr;
  }
}
</style>