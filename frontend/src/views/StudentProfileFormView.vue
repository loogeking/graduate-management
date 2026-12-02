<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, getColleges, getMajors } from '../api/client'
import { createStudentProfile, getStudentProfile, updateStudentProfile } from '../api/studentProfile'
import { currentUser } from '../auth/session'
import {
  ETHNICITIES,
  GENDERS,
  POLITICAL_STATUSES,
  STUDENT_NO_PATTERN,
  passwordIssue,
  studentNameIssue,
} from '../constants/studentFields'
import { PROVINCES, REGIONS, joinNativePlace, splitNativePlace } from '../constants/chinaRegions'

const route = useRoute()
const router = useRouter()

const editingId = ref(route.params.id ? Number(route.params.id) : null)
const isEditing = computed(() => editingId.value !== null)
const isViewMode = computed(() => route.name === 'student-view')
const pageTitle = computed(() => {
  if (isViewMode.value) {
    return '查看档案'
  }
  return isEditing.value ? '编辑档案' : '新增档案'
})

const colleges = ref([])
const majors = ref([])
const loading = ref(true)
const submitting = ref(false)
const errorMessage = ref('')
const accessDenied = ref(false)
const deniedCollegeName = ref('')
const loadFailed = ref(false)

const form = reactive({
  studentNo: '',
  studentName: '',
  gender: GENDERS[0],
  ethnicity: '汉族',
  politicalStatus: '共青团员',
  collegeId: '',
  majorId: '',
  admissionYear: 2022,
  graduationDate: '',
  initialPassword: '',
})

const nativeProvince = ref('')
const nativeCity = ref('')
const graduationDateText = ref('')

function pad(value) {
  return String(value).padStart(2, '0')
}

// 输入时按 ××××/××/×× 掩码格式化
function formatDateMask(raw) {
  const digits = String(raw ?? '').replace(/\D/g, '').slice(0, 8)
  const parts = []
  if (digits.length > 0) {
    parts.push(digits.slice(0, 4))
  }
  if (digits.length > 4) {
    parts.push(digits.slice(4, 6))
  }
  if (digits.length > 6) {
    parts.push(digits.slice(6, 8))
  }
  return parts.join('/')
}

// 完整且合法的 ××××/××/×× 转成接口需要的 yyyy-MM-dd
function toIsoDate(text) {
  const matched = /^(\d{4})\/(\d{2})\/(\d{2})$/.exec(text)
  if (!matched) {
    return ''
  }
  const year = Number(matched[1])
  const month = Number(matched[2])
  const day = Number(matched[3])
  const date = new Date(year, month - 1, day)
  if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
    return ''
  }
  return `${year}-${pad(month)}-${pad(day)}`
}

function onGraduationInput(event) {
  graduationDateText.value = formatDateMask(event.target.value)
  form.graduationDate = toIsoDate(graduationDateText.value)
}
const nativeCities = computed(() => (
  nativeProvince.value
    ? [...(REGIONS[nativeProvince.value] ?? [])].sort((left, right) => left.localeCompare(right, 'zh'))
    : []
))
const provinceOptions = computed(() => [...PROVINCES].sort((left, right) => left.localeCompare(right, 'zh')))

function onProvinceChange() {
  nativeCity.value = nativeCities.value.length === 1 ? nativeCities.value[0] : ''
}

const formMajors = computed(() => majors.value.filter(
  (major) => !form.collegeId || String(major.collegeId) === String(form.collegeId),
))

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    const [collegeList, majorList] = await Promise.all([getColleges(), getMajors()])
    colleges.value = collegeList
    majors.value = majorList

    if (isEditing.value) {
      const profile = await getStudentProfile(editingId.value)
      // 只读详情页不限制学院；编辑模式才校验归属
      if (!isViewMode.value
        && currentUser.value?.role !== 'SUPER_ADMIN'
        && String(profile.collegeId) !== String(currentUser.value?.collegeId ?? '')) {
        deniedCollegeName.value = profile.collegeName
        accessDenied.value = true
        loading.value = false
        return
      }
      const place = splitNativePlace(profile.nativePlace)
      nativeProvince.value = place.province
      nativeCity.value = place.city
      Object.assign(form, {
        studentNo: profile.studentNo,
        studentName: profile.studentName,
        gender: profile.gender,
        ethnicity: profile.ethnicity,
        politicalStatus: profile.politicalStatus,
        collegeId: String(profile.collegeId),
        majorId: String(profile.majorId),
        admissionYear: profile.admissionYear,
        graduationDate: profile.graduationDate,
      })
      graduationDateText.value = (profile.graduationDate ?? '').replace(/-/g, '/')
      return
    }

    if (collegeList.length) {
      form.collegeId = String(collegeList[0].id)
    }
  } catch (error) {
    loadFailed.value = true
    errorMessage.value = error instanceof ApiError ? error.message : '表单数据加载失败。'
  } finally {
    loading.value = false
  }
}

function validate() {
  if (!STUDENT_NO_PATTERN.test(form.studentNo.trim())) {
    return '学号必须是 13 位数字'
  }
  const nameIssue = studentNameIssue(form.studentName)
  if (nameIssue) {
    return nameIssue
  }
  if (!GENDERS.includes(form.gender)) {
    return '性别只能是 男 或 女'
  }
  if (!ETHNICITIES.includes(form.ethnicity.trim())) {
    return '民族必须是国家标准的 56 个民族之一，例如：汉族、回族'
  }
  if (!nativeProvince.value) {
    return '请选择籍贯省份'
  }
  if (!nativeCity.value) {
    return '请选择籍贯城市'
  }
  if (!POLITICAL_STATUSES.includes(form.politicalStatus)) {
    return '请选择有效的政治面貌'
  }
  if (!form.collegeId || !form.majorId) {
    return '请选择学院和专业'
  }
  if (!form.graduationDate) {
    return graduationDateText.value
      ? '毕业日期不合法，请按 ××××/××/×× 填写'
      : '请填写毕业日期（××××/××/××）'
  }
  if (!isEditing.value) {
    const issue = passwordIssue(form.initialPassword)
    if (issue) {
      return issue
    }
  }
  return null
}

async function submit() {
  const issue = validate()
  if (issue) {
    errorMessage.value = issue
    return
  }

  submitting.value = true
  errorMessage.value = ''
  try {
    if (isEditing.value) {
      await updateStudentProfile(editingId.value, {
        studentName: form.studentName.trim(),
        gender: form.gender,
        ethnicity: form.ethnicity.trim(),
        nativePlace: joinNativePlace(nativeProvince.value, nativeCity.value),
        politicalStatus: form.politicalStatus,
        collegeId: Number(form.collegeId),
        majorId: Number(form.majorId),
        admissionYear: Number(form.admissionYear),
        graduationDate: form.graduationDate,
      })
      await router.push({ name: 'students', query: { flash: `已保存学号 ${form.studentNo} 的档案` } })
    } else {
      await createStudentProfile({
        studentNo: form.studentNo.trim(),
        studentName: form.studentName.trim(),
        gender: form.gender,
        ethnicity: form.ethnicity.trim(),
        nativePlace: joinNativePlace(nativeProvince.value, nativeCity.value),
        politicalStatus: form.politicalStatus,
        collegeId: Number(form.collegeId),
        majorId: Number(form.majorId),
        admissionYear: Number(form.admissionYear),
        graduationDate: form.graduationDate,
        initialPassword: form.initialPassword,
      })
      await router.push({ name: 'students', query: { flash: `已创建学号 ${form.studentNo.trim()} 的档案` } })
    }
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '保存失败，请稍后重试。'
  } finally {
    submitting.value = false
  }
}

function cancel() {
  router.push({ name: 'students' })
}

onMounted(load)
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">STUDENT PROFILE</p>
        <h1>{{ pageTitle }}</h1>
      </div>
      <button class="button button-quiet" type="button" @click="cancel">返回列表</button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>

    <section v-if="accessDenied" class="form-panel">
      <div class="section-title">
        <h2>无权编辑</h2>
      </div>
      <p class="notice notice-error">无权维护其他学院的数据</p>
      <p class="muted-copy denied-hint">
        该学生属于「{{ deniedCollegeName }}」。学院管理员只能维护本学院的档案，请返回列表后筛选本学院。
      </p>
      <div class="form-actions">
        <button class="button" type="button" @click="cancel">返回列表</button>
      </div>
    </section>

    <section v-else class="form-panel">
      <p v-if="loading" class="empty-state">正在加载…</p>
      <p v-else-if="loadFailed" class="empty-state">档案不存在或已删除，请返回列表。</p>

      <template v-else>
        <fieldset class="profile-form" :disabled="isViewMode">
          <label class="field">
            <span>学号</span>
            <input
              v-model="form.studentNo"
              :disabled="isEditing"
              maxlength="13"
              inputmode="numeric"
              placeholder="13 位数字"
            >
            <small>{{ isEditing ? '学号不可修改' : '13 位数字，按文本保存以保留前导零' }}</small>
          </label>

          <label class="field">
            <span>姓名</span>
            <input v-model="form.studentName" maxlength="20" placeholder="2-20 个汉字">
            <small>只允许汉字，少数民族姓名可用「·」分隔</small>
          </label>

          <label class="field">
            <span>性别</span>
            <select v-model="form.gender">
              <option v-for="item in GENDERS" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>

          <label class="field">
            <span>民族</span>
            <input v-model="form.ethnicity" maxlength="50" placeholder="如：汉族">
            <small>需为国家标准民族名称，可输入后由系统校验</small>
          </label>

          <div class="field">
            <span>籍贯</span>
            <div class="native-selects">
              <select v-model="nativeProvince" aria-label="籍贯省份" @change="onProvinceChange">
                <option value="">选择省份</option>
                <option v-for="item in provinceOptions" :key="item" :value="item">{{ item }}</option>
              </select>
              <select v-model="nativeCity" aria-label="籍贯城市" :disabled="!nativeProvince">
                <option value="">选择城市</option>
                <option v-for="item in nativeCities" :key="item" :value="item">{{ item }}</option>
              </select>
            </div>
            <small>先选省份，再选城市；直辖市两个选项同名</small>
          </div>

          <label class="field">
            <span>政治面貌</span>
            <select v-model="form.politicalStatus">
              <option v-for="item in POLITICAL_STATUSES" :key="item" :value="item">{{ item }}</option>
            </select>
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
            <input
              :value="graduationDateText"
              maxlength="10"
              inputmode="numeric"
              placeholder="××××/××/××"
              @input="onGraduationInput"
            >
            <small>按 ××××/××/×× 填写，例如 2028/06/30</small>
          </label>

          <label v-if="!isEditing" class="field">
            <span>初始密码</span>
            <input v-model="form.initialPassword" maxlength="20" placeholder="8-20 位，含大小写/数字/符号至少三类">
            <small>学生首次登录使用该密码，以摘要形式保存</small>
          </label>
        </fieldset>

        <div class="form-actions">
          <button
            v-if="!isViewMode"
            class="button button-primary"
            type="button"
            :disabled="submitting"
            @click="submit"
          >
            {{ submitting ? '正在保存' : (isEditing ? '保存修改' : '创建档案') }}
          </button>
          <button class="button" type="button" :disabled="submitting" @click="cancel">
            {{ isViewMode ? '返回列表' : '取消' }}
          </button>
        </div>
      </template>
    </section>
  </main>
</template>

<style scoped>
.profile-form {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  align-items: start;
  gap: 18px 20px;
  margin: 0;
  padding: 0;
  border: 0;
}

.profile-form .field {
  align-content: start;
}

.form-actions {
  display: flex;
  gap: 12px;
  margin-top: 26px;
  padding-top: 20px;
  border-top: 1px solid #edf0ea;
}

.native-selects {
  display: flex;
  gap: 8px;
}

.native-selects select {
  flex: 1;
  min-width: 0;
}

.denied-hint {
  margin-top: 14px;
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
}
</style>