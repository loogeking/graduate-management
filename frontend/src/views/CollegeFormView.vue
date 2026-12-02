<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '../api/client'
import { createCollege, getCollege, updateCollege } from '../api/catalog'

const route = useRoute()
const router = useRouter()

const collegeId = ref(route.params.id ? Number(route.params.id) : null)
const isEditing = computed(() => collegeId.value !== null)
const loading = ref(false)
const submitting = ref(false)
const errorMessage = ref('')

const form = reactive({
  collegeCode: '',
  collegeName: '',
  enabled: true,
})

async function load() {
  if (!isEditing.value) {
    return
  }
  loading.value = true
  try {
    const college = await getCollege(collegeId.value)
    Object.assign(form, {
      collegeCode: college.collegeCode,
      collegeName: college.collegeName,
      enabled: college.enabled,
    })
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '学院资料加载失败。'
  } finally {
    loading.value = false
  }
}

function validate() {
  for (const value of [form.collegeCode.trim(), form.collegeName.trim()]) {
    if (!value) {
      return '学院编号和名称都不能为空'
    }
  }
  if (form.collegeCode.trim().length > 32) {
    return '学院编号不能超过 32 个字符'
  }
  if (!/^[A-Za-z0-9][A-Za-z0-9_-]*$/.test(form.collegeCode.trim())) {
    return '学院编号只能以字母或数字开头，由字母、数字、下划线、连字符组成'
  }
  if (form.collegeName.trim().length > 100) {
    return '学院名称不能超过 100 个字符'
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
      await updateCollege(collegeId.value, {
        collegeCode: form.collegeCode.trim(),
        collegeName: form.collegeName.trim(),
        enabled: form.enabled,
      })
    } else {
      await createCollege({
        collegeCode: form.collegeCode.trim(),
        collegeName: form.collegeName.trim(),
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

onMounted(load)
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">COLLEGE</p>
        <h1>{{ isEditing ? '编辑学院' : '新增学院' }}</h1>
      </div>
      <button class="button button-quiet" type="button" @click="cancel">返回学院与专业</button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>

    <section class="form-panel">
      <p v-if="loading" class="empty-state">正在加载…</p>

      <template v-else>
        <div class="college-form">
          <label class="field">
            <span>学院编号</span>
            <input v-model="form.collegeCode" maxlength="32" placeholder="如 ISE">
            <small>字母或数字开头，可含下划线与连字符，最多 32 字符</small>
          </label>

          <label class="field">
            <span>学院名称</span>
            <input v-model="form.collegeName" maxlength="100" placeholder="如 信息与软件工程">
          </label>

          <label v-if="isEditing" class="field">
            <span>状态</span>
            <select v-model="form.enabled">
              <option :value="true">启用</option>
              <option :value="false">停用</option>
            </select>
            <small>停用后不能被新建的专业或学生档案引用，已有数据不受影响</small>
          </label>
        </div>

        <div class="form-actions">
          <button class="button button-primary" type="button" :disabled="submitting" @click="submit">
            {{ submitting ? '正在保存' : (isEditing ? '保存修改' : '创建学院') }}
          </button>
          <button class="button" type="button" :disabled="submitting" @click="cancel">取消</button>
        </div>
      </template>
    </section>
  </main>
</template>

<style scoped>
.college-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-items: start;
  gap: 18px 20px;
}

.college-form .field {
  align-content: start;
}

.form-actions {
  display: flex;
  gap: 12px;
  margin-top: 26px;
  padding-top: 20px;
  border-top: 1px solid #edf0ea;
}

@media (max-width: 700px) {
  .college-form {
    grid-template-columns: 1fr;
  }
}
</style>