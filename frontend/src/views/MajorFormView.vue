<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '../api/client'
import { createMajor, getMajor, listColleges, updateMajor } from '../api/catalog'
import { currentUser } from '../auth/session'

const route = useRoute()
const router = useRouter()

const majorId = ref(route.params.id ? Number(route.params.id) : null)
const isEditing = computed(() => majorId.value !== null)
const loading = ref(false)
const submitting = ref(false)
const errorMessage = ref('')
const colleges = ref([])

const isSuperAdmin = computed(() => currentUser.value?.role === 'SUPER_ADMIN')

// 从「学院与专业」页某个学院点进来时，所属学院已经确定，不再让改
const collegeLocked = computed(() => !isEditing.value && Boolean(route.query.collegeId))
const showCollegeSelect = computed(() => !isEditing.value && !collegeLocked.value)
const lockedCollege = computed(() => colleges.value.find(
  (item) => String(item.id) === String(form.collegeId),
))
const lockedCollegeName = computed(() => (lockedCollege.value ? lockedCollege.value.collegeName : ''))

// 各学院的专业编号与名称示例，用于灰色提示文字
const MAJOR_EXAMPLES = {
  ISE: { code: '如 CS', name: '如 计算机科学与技术' },
  TTE: { code: '如 TR', name: '如 交通运输' },
  SEM: { code: '如 ACC', name: '如 会计学' },
}
const example = computed(() => MAJOR_EXAMPLES[lockedCollege.value?.collegeCode] ?? {
  code: '如 CS',
  name: '如 计算机科学与技术',
})

const form = reactive({
  majorCode: '',
  majorName: '',
  collegeId: route.query.collegeId ? String(route.query.collegeId) : '',
  enabled: true,
})

async function load() {
  loading.value = true
  try {
    colleges.value = await listColleges({ includeDisabled: true })

    if (isEditing.value) {
      const major = await getMajor(majorId.value)
      Object.assign(form, {
        majorCode: major.majorCode,
        majorName: major.majorName,
        collegeId: String(major.collegeId),
        enabled: major.enabled,
      })
    } else if (!form.collegeId && colleges.value.length) {
      const firstEnabled = colleges.value.find((item) => item.enabled) ?? colleges.value[0]
      form.collegeId = String(firstEnabled.id)
    }
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '专业资料加载失败。'
  } finally {
    loading.value = false
  }
}

function validate() {
  if (!form.majorCode.trim()) {
    return '专业编号不能为空'
  }
  if (!/^[A-Za-z0-9][A-Za-z0-9_-]*$/.test(form.majorCode.trim())) {
    return '专业编号只能以字母或数字开头，由字母、数字、下划线、连字符组成'
  }
  if (form.majorCode.trim().length > 32) {
    return '专业编号不能超过 32 个字符'
  }
  if (!form.majorName.trim()) {
    return '专业名称不能为空'
  }
  if (form.majorName.trim().length > 100) {
    return '专业名称不能超过 100 个字符'
  }
  if (!form.collegeId) {
    return '请选择所属学院'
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
      await updateMajor(majorId.value, {
        majorCode: form.majorCode.trim(),
        majorName: form.majorName.trim(),
        enabled: form.enabled,
      })
    } else {
      await createMajor({
        majorCode: form.majorCode.trim(),
        majorName: form.majorName.trim(),
        collegeId: Number(form.collegeId),
      })
    }
    await router.push({ name: 'catalog' })
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '保存失败，请稍后重试。'
  } finally {
    submitting.value = false
  }
}

function cancel() {
  router.push({ name: 'catalog' })
}

onMounted(() => {
  if (!isSuperAdmin.value) {
    errorMessage.value = '只有超级管理员可以维护专业'
  }
  load()
})
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">MAJOR</p>
        <h1>{{ isEditing ? '编辑专业' : '新增专业' }}</h1>
      </div>
      <button class="button button-quiet" type="button" @click="cancel">返回学院与专业</button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>

    <section class="form-panel">
      <p v-if="loading" class="empty-state">正在加载…</p>

      <template v-else>
        <div class="major-form">
          <label class="field">
            <span>专业编号</span>
            <input v-model="form.majorCode" maxlength="32" :placeholder="example.code">
            <small>字母或数字开头，可含下划线与连字符</small>
          </label>

          <label class="field">
            <span>专业名称</span>
            <input v-model="form.majorName" maxlength="100" :placeholder="example.name">
          </label>

          <label v-if="showCollegeSelect" class="field">
            <span>所属学院</span>
            <select v-model="form.collegeId">
              <option value="">请选择学院</option>
              <option v-for="college in colleges" :key="college.id" :value="String(college.id)">
                {{ college.collegeName }}{{ college.enabled ? '' : '（已停用）' }}
              </option>
            </select>
          </label>

          <div v-else class="field">
            <span>所属学院</span>
            <p class="locked-value">{{ lockedCollegeName }}</p>
            <small>
              {{ isEditing
                ? '专业的所属学院创建后不可修改'
                : '从「学院与专业」页进入时已确定；如需更换，请返回列表重新选择学院' }}
            </small>
          </div>

          <label v-if="isEditing" class="field">
            <span>状态</span>
            <select v-model="form.enabled">
              <option :value="true">启用</option>
              <option :value="false">停用</option>
            </select>
            <small>停用后不能被新建的学生档案引用，已有数据不受影响</small>
          </label>
        </div>

        <div class="form-actions">
          <button class="button button-primary" type="button" :disabled="submitting" @click="submit">
            {{ submitting ? '正在保存' : (isEditing ? '保存修改' : '创建专业') }}
          </button>
          <button class="button" type="button" :disabled="submitting" @click="cancel">取消</button>
        </div>
      </template>
    </section>
  </main>
</template>

<style scoped>
.major-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-items: start;
  gap: 18px 20px;
}

.major-form .field {
  align-content: start;
}

.locked-value {
  min-height: 44px;
  padding: 9px 12px;
  border: 1px solid #e3e7df;
  border-radius: 5px;
  background: #f7f8f5;
  color: #4a544c;
  font-size: 13px;
  font-weight: 400;
}

.form-actions {
  display: flex;
  gap: 12px;
  margin-top: 26px;
  padding-top: 20px;
  border-top: 1px solid #edf0ea;
}

@media (max-width: 700px) {
  .major-form {
    grid-template-columns: 1fr;
  }
}
</style>