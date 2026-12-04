<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ApiError } from '../api/client'
import {
  getDestinationEligibility,
  getMyCurrentDestination,
  listMySubmissions,
  submitDestination,
  validateDestinationForm,
} from '../api/destination'
import { getMyProfile } from '../api/studentProfile'
import {
  DESTINATION_TYPES,
  destinationTypeLabel,
  submissionStatusClass,
  submissionStatusLabel,
} from '../constants/destination'

const profile = ref(null)
const eligibility = ref(null)
const submissions = ref([])
const currentDestination = ref(null)
const loading = ref(true)
const validating = ref(false)
const submitting = ref(false)
const errorMessage = ref('')
const successMessage = ref('')
const result = ref(null)

const form = reactive({
  destinationType: 'EMPLOYED',
  employerOrSchool: '',
  studyMajor: '',
  employmentDate: '',
  enrollmentDate: '',
})

const eligible = computed(() => eligibility.value?.eligible === true)
const hasPending = computed(() => submissions.value.some((item) => item.status === 'PENDING'))
const returnedSubmission = computed(
  () => submissions.value.find((item) => item.status === 'RETURNED') ?? null,
)

const clientIssue = computed(() => {
  if (!eligible.value) {
    return '尚未达到毕业日期，暂时不能填报毕业去向。'
  }
  if (hasPending.value) {
    return '已有待审核的去向申请，请等待学院管理员审核。审核期间不能重复提交。'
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

const canValidate = computed(() => !clientIssue.value && !validating.value && !submitting.value)
const canSubmit = computed(() => !clientIssue.value && !submitting.value && !validating.value)

const resultUnitLabel = computed(() => {
  if (result.value?.destinationType === 'FURTHER_STUDY') {
    return '升学院校'
  }
  if (result.value?.destinationType === 'EMPLOYED') {
    return '就业单位'
  }
  return '就业单位 / 升学院校'
})

function resultUnitValue() {
  if (!result.value) {
    return '—'
  }
  if (result.value.destinationType === 'UNEMPLOYED') {
    return '不适用（未就业）'
  }
  return result.value.employerOrSchool || '—'
}

function resultMajorValue() {
  if (!result.value) {
    return '—'
  }
  if (result.value.destinationType === 'UNEMPLOYED') {
    return '不适用（未就业）'
  }
  if (result.value.destinationType === 'EMPLOYED') {
    return '已清空'
  }
  return result.value.studyMajor || '—'
}

function resultEmploymentDateValue() {
  if (!result.value) {
    return '—'
  }
  if (result.value.destinationType !== 'EMPLOYED') {
    return '不适用'
  }
  return result.value.employmentDate || '未填写'
}

function resultEnrollmentDateValue() {
  if (!result.value) {
    return '—'
  }
  if (result.value.destinationType !== 'FURTHER_STUDY') {
    return '不适用'
  }
  return result.value.enrollmentDate || '未填写'
}

// 切换类别时清理已经失效的类别字段，和服务端 DestinationFieldRules 的规则保持一致。
watch(() => form.destinationType, (type) => {
  if (type === 'UNEMPLOYED') {
    form.employerOrSchool = ''
    form.studyMajor = ''
    form.employmentDate = ''
    form.enrollmentDate = ''
  } else if (type === 'EMPLOYED') {
    form.studyMajor = ''
    form.enrollmentDate = ''
  } else if (type === 'FURTHER_STUDY') {
    form.employmentDate = ''
  }
  result.value = null
  successMessage.value = ''
  errorMessage.value = ''
})

function describeError(error, fallback) {
  return error instanceof ApiError ? error.message : fallback
}

function buildPayload() {
  return {
    destinationType: form.destinationType,
    employerOrSchool: form.employerOrSchool.trim() || null,
    studyMajor: form.studyMajor.trim() || null,
    employmentDate: form.destinationType === 'EMPLOYED' ? form.employmentDate || null : null,
    enrollmentDate: form.destinationType === 'FURTHER_STUDY' ? form.enrollmentDate || null : null,
  }
}

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    const [profileData, eligibilityData, history, current] = await Promise.all([
      getMyProfile(),
      getDestinationEligibility(),
      listMySubmissions(),
      getMyCurrentDestination(),
    ])
    profile.value = profileData
    eligibility.value = eligibilityData
    submissions.value = history
    currentDestination.value = current
  } catch (error) {
    errorMessage.value = describeError(error, '去向表单加载失败，请稍后重试。')
  } finally {
    loading.value = false
  }
}

function formatDateTime(value) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(0, 16)
}

async function loadSubmissions() {
  submissions.value = await listMySubmissions()
}

async function validate() {
  if (!canValidate.value) {
    return
  }
  validating.value = true
  errorMessage.value = ''
  successMessage.value = ''
  result.value = null
  try {
    result.value = await validateDestinationForm(buildPayload())
    successMessage.value = '校验通过。下面是按类别规则清理后的内容；点“提交申请”才会生成申请记录。'
  } catch (error) {
    errorMessage.value = describeError(error, '校验失败，请稍后重试。')
  } finally {
    validating.value = false
  }
}

async function submit() {
  if (!canSubmit.value) {
    return
  }
  submitting.value = true
  errorMessage.value = ''
  successMessage.value = ''
  result.value = null
  try {
    const submission = await submitDestination(buildPayload())
    successMessage.value =
      `去向申请已提交（编号 ${submission.id}），当前状态：待审核。`
    await loadSubmissions()
  } catch (error) {
    errorMessage.value = describeError(error, '提交失败，请稍后重试。')
    if (error instanceof ApiError && error.status === 409) {
      // 另一请求已经创建待审申请时，刷新列表让页面进入“禁止重复提交”状态。
      await loadSubmissions()
    }
  } finally {
    submitting.value = false
  }
}

function loadReturnedContent() {
  const item = returnedSubmission.value
  if (!item) {
    return
  }
  form.destinationType = item.destinationType
  form.employerOrSchool = item.employerOrSchool || ''
  form.studyMajor = item.studyMajor || ''
  form.employmentDate = item.employmentDate || ''
  form.enrollmentDate = item.enrollmentDate || ''
  result.value = null
  errorMessage.value = ''
  successMessage.value = '已载入被退回的申请内容，修改后可直接提交。'
}

function startChange() {
  const current = currentDestination.value
  if (!current) {
    return
  }
  form.destinationType = current.destinationType
  form.employerOrSchool = current.employerOrSchool || ''
  form.studyMajor = current.studyMajor || ''
  form.employmentDate = current.employmentDate || ''
  form.enrollmentDate = current.enrollmentDate || ''
  result.value = null
  errorMessage.value = ''
  successMessage.value = '已载入当前去向，修改后提交将作为变更申请；审核通过前仍使用旧去向。'
}

onMounted(load)
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">MY DESTINATION</p>
        <h1>我的毕业去向</h1>
      </div>
      <button class="button button-quiet" type="button" :disabled="loading" @click="load">
        {{ loading ? '正在加载' : '刷新' }}
      </button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage" class="notice notice-success" role="status">{{ successMessage }}</p>

    <p v-if="loading" class="empty-state">正在加载去向表单…</p>

    <template v-else-if="profile">
      <section class="form-panel">
        <div class="section-title">
          <h2>填报资格</h2>
          <span class="state-pill" :class="eligible ? 'state-enabled' : 'state-disabled'">
            {{ eligibility ? (eligible ? '已到毕业日期' : '未到毕业日期') : '资格检查中' }}
          </span>
        </div>
        <p v-if="eligibility" class="eligibility-text">{{ eligibility.message }}</p>
        <p v-if="eligibility" class="muted-copy">
          毕业日期 {{ eligibility.graduationDate }} · 今天 {{ eligibility.today }}
          <template v-if="!eligible"> · 距毕业还有 {{ eligibility.daysUntilGraduation }} 天</template>
        </p>
      </section>

      <section class="form-panel">
        <div class="section-title">
          <h2>当前有效去向</h2>
          <span>审核通过后更新</span>
        </div>

        <template v-if="currentDestination">
          <dl class="service-details">
            <div><dt>去向类别</dt><dd>{{ destinationTypeLabel(currentDestination.destinationType) }}</dd></div>
            <div>
              <dt>{{ currentDestination.destinationType === 'FURTHER_STUDY' ? '升学院校' : '就业单位' }}</dt>
              <dd>{{ currentDestination.employerOrSchool || '—' }}</dd>
            </div>
            <div v-if="currentDestination.studyMajor">
              <dt>升学专业</dt><dd>{{ currentDestination.studyMajor }}</dd>
            </div>
            <div v-if="currentDestination.employmentDate">
              <dt>就业日期</dt><dd>{{ currentDestination.employmentDate }}</dd>
            </div>
            <div v-if="currentDestination.enrollmentDate">
              <dt>入学日期</dt><dd>{{ currentDestination.enrollmentDate }}</dd>
            </div>
            <div><dt>来源申请</dt><dd>#{{ currentDestination.sourceSubmissionId }}</dd></div>
            <div><dt>最近更新</dt><dd>{{ formatDateTime(currentDestination.updatedAt) }}</dd></div>
          </dl>
          <p class="muted-copy hint">
            {{ hasPending
              ? '新申请正在审核，当前仍使用以上去向；审核通过后才会替换。'
              : '新的申请审核通过前，这里继续显示旧的当前去向。' }}
          </p>
          <div v-if="!hasPending && eligible" class="current-actions">
            <button class="button button-quiet" type="button" @click="startChange">
              申请变更当前去向
            </button>
          </div>
        </template>
        <p v-else class="empty-state">暂无当前有效去向。审核通过后会自动更新。</p>
      </section>

      <section class="form-panel">
        <div class="section-title">
          <h2>{{ currentDestination ? '申请变更去向' : '去向表单' }}</h2>
          <span>{{ currentDestination ? '提交后作为变更申请，审核通过前仍使用旧去向' : '校验通过后可提交为待审核申请' }}</span>
        </div>

        <p v-if="returnedSubmission && !hasPending" class="notice notice-info">
          上一条申请已被退回：{{ returnedSubmission.reviewComment || '（未填写意见）' }}
          <button class="text-button load-returned" type="button" @click="loadReturnedContent">
            载入退回内容
          </button>
        </p>

        <p v-if="clientIssue" class="notice notice-info">{{ clientIssue }}</p>

        <div class="destination-form">
          <label class="field">
            <span>去向类别</span>
            <select v-model="form.destinationType" :disabled="!eligible || hasPending">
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
              :disabled="!eligible || hasPending"
              :placeholder="form.destinationType === 'FURTHER_STUDY' ? '例如：示例大学' : '例如：示例科技公司'"
            >
          </label>

          <label v-if="form.destinationType === 'FURTHER_STUDY'" class="field">
            <span>升学专业</span>
            <input
              v-model="form.studyMajor"
              type="text"
              maxlength="100"
              :disabled="!eligible || hasPending"
              placeholder="例如：软件工程"
            >
          </label>

          <label v-if="form.destinationType === 'EMPLOYED'" class="field">
            <span>就业日期（可选）</span>
            <input v-model="form.employmentDate" type="date" :disabled="!eligible || hasPending">
          </label>

          <label v-if="form.destinationType === 'FURTHER_STUDY'" class="field">
            <span>入学日期（可选）</span>
            <input v-model="form.enrollmentDate" type="date" :disabled="!eligible || hasPending">
          </label>

          <p v-if="form.destinationType === 'UNEMPLOYED'" class="muted-copy form-note">
            未就业不保存单位、院校、专业和日期；从其他类别切换过来时，这些字段会被清空。
          </p>
        </div>

        <p class="muted-copy hint">
          前端先检查必填项，服务端会用同一套规则再次校验；直接调用接口也不能绕过字段规则。
        </p>

        <div class="form-actions">
          <button class="button button-quiet" type="button" :disabled="!canValidate" @click="validate">
            {{ validating ? '正在校验' : '校验表单' }}
          </button>
          <button class="button button-primary" type="button" :disabled="!canSubmit" @click="submit">
            {{ submitting ? '正在提交' : '提交申请' }}
          </button>
        </div>
      </section>

      <section v-if="result" class="form-panel">
        <div class="section-title">
          <h2>校验通过</h2>
          <span>按类别规则清理后的字段</span>
        </div>
        <dl class="service-details result-details">
          <div><dt>去向类别</dt><dd>{{ destinationTypeLabel(result.destinationType) }}</dd></div>
          <div><dt>{{ resultUnitLabel }}</dt><dd>{{ resultUnitValue() }}</dd></div>
          <div><dt>升学专业</dt><dd>{{ resultMajorValue() }}</dd></div>
          <div><dt>就业日期</dt><dd>{{ resultEmploymentDateValue() }}</dd></div>
          <div><dt>入学日期</dt><dd>{{ resultEnrollmentDateValue() }}</dd></div>
        </dl>
        <p class="muted-copy hint">
          预校验不会产生申请记录；点“提交申请”后才会生成一条待审核申请。
        </p>
      </section>

      <section class="form-panel">
        <div class="section-title">
          <h2>我的申请</h2>
          <span>共 {{ submissions.length }} 条</span>
        </div>

        <table v-if="submissions.length" class="submission-table">
          <thead>
            <tr>
              <th>提交时间</th><th>类别</th><th>单位 / 院校</th><th>升学专业</th>
              <th>就业 / 入学日期</th><th>状态</th><th>审核意见</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in submissions" :key="item.id">
              <td>{{ formatDateTime(item.createdAt) }}</td>
              <td>{{ destinationTypeLabel(item.destinationType) }}</td>
              <td>{{ item.employerOrSchool || '—' }}</td>
              <td>{{ item.studyMajor || '—' }}</td>
              <td>{{ item.employmentDate || item.enrollmentDate || '—' }}</td>
              <td>
                <span class="state-pill" :class="submissionStatusClass(item.status)">
                  {{ submissionStatusLabel(item.status) }}
                </span>
              </td>
              <td class="wrap-cell">{{ item.reviewComment || '—' }}</td>
            </tr>
          </tbody>
        </table>
        <p v-else class="empty-state">还没有提交过去向申请。</p>
      </section>
    </template>

    <p v-else-if="!loading" class="empty-state">尚未建立学生档案，请联系学院管理员。</p>
  </main>
</template>

<style scoped>
.eligibility-text {
  margin: 10px 0 6px;
  font-weight: 600;
  color: #2f3a32;
}

.destination-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px 20px;
  margin-top: 8px;
}

.form-note {
  grid-column: 1 / -1;
  margin: 0;
  font-size: 12px;
}

.hint {
  margin-top: 16px;
  font-size: 12px;
}

.form-actions {
  display: flex;
  gap: 12px;
  margin-top: 18px;
}

.result-details {
  margin-top: 12px;
}

.notice-info {
  border-color: #d7e3d0;
  background: #f4f8f1;
  color: #4a5b45;
}

.load-returned {
  margin-left: 8px;
}

.current-actions {
  margin-top: 12px;
}

.submission-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.submission-table th,
.submission-table td {
  padding: 9px 10px;
  border-bottom: 1px solid #edf0ea;
  text-align: left;
  vertical-align: top;
}

.submission-table th {
  color: #6f7a71;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}

.wrap-cell {
  max-width: 220px;
  white-space: normal;
  word-break: break-word;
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

@media (max-width: 760px) {
  .destination-form {
    grid-template-columns: 1fr;
  }

  .submission-table {
    display: block;
    overflow-x: auto;
  }
}
</style>