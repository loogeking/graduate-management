<script setup>
import { computed, nextTick, ref } from 'vue'
import { ApiError } from '../api/client'
import { confirmRoster, previewRoster } from '../api/importBatch'

const fileInput = ref(null)
const resultPanel = ref(null)
const admissionYear = ref(new Date().getFullYear())
const selectedFile = ref(null)
const previewing = ref(false)
const confirming = ref(false)
const errorMessage = ref('')
const successMessage = ref('')
const preview = ref(null)
const previewedYear = ref(null)
const previewedFileName = ref('')

const canPreview = computed(() =>
  Boolean(selectedFile.value) && Number.isInteger(Number(admissionYear.value))
  && !previewing.value && !confirming.value)

const canConfirm = computed(() =>
  Boolean(preview.value)
  && preview.value.errors.length === 0
  && preview.value.totalRows > 0
  && previewedYear.value === Number(admissionYear.value)
  && previewedFileName.value === selectedFile.value?.name
  && !previewing.value && !confirming.value)

function resetPreview() {
  preview.value = null
  previewedYear.value = null
  previewedFileName.value = ''
}

// 同一「字段 + 原因」只显示一行，行号合并展示，避免 150 行同样的错误刷屏。
const groupedErrors = computed(() => {
  if (!preview.value) {
    return []
  }
  const groups = new Map()
  for (const item of preview.value.errors) {
    const key = `${item.field}\u0000${item.message}`
    if (!groups.has(key)) {
      groups.set(key, { field: item.field, message: item.message, rows: [] })
    }
    groups.get(key).rows.push(item.row)
  }
  return [...groups.values()].map((group) => ({
    field: group.field,
    message: group.message,
    count: group.rows.length,
    rowsText: formatRows(group.rows),
  }))
})

function formatRows(rows) {
  const sorted = [...rows].sort((left, right) => left - right)
  if (sorted.length === 1) {
    return String(sorted[0])
  }
  const contiguous = sorted.every((row, index) => index === 0 || row === sorted[index - 1] + 1)
  if (contiguous) {
    return `${sorted[0]}–${sorted[sorted.length - 1]}`
  }
  const head = sorted.slice(0, 8).join('、')
  return sorted.length > 8 ? `${head} 等` : head
}

function onFileChange(event) {
  selectedFile.value = event.target.files?.[0] ?? null
  resetPreview()
  errorMessage.value = ''
  successMessage.value = ''
}

function describeError(error, fallback) {
  return error instanceof ApiError ? error.message : fallback
}

async function showValidationErrors(error) {
  preview.value = error.data
  const count = error.data.errors.length
  errorMessage.value = `${error.message}（共 ${count} 处错误，已在下方「校验结果」列出）`
  await nextTick()
  resultPanel.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

async function runPreview() {
  previewing.value = true
  errorMessage.value = ''
  successMessage.value = ''
  resetPreview()

  try {
    const result = await previewRoster(selectedFile.value, Number(admissionYear.value))
    preview.value = result
    previewedYear.value = Number(admissionYear.value)
    previewedFileName.value = selectedFile.value.name
    successMessage.value = `校验通过：共 ${result.totalRows} 条记录，全部可以导入。`
  } catch (error) {
    if (error instanceof ApiError && error.data?.errors) {
      await showValidationErrors(error)
    } else {
      errorMessage.value = describeError(error, '预览失败，请稍后重试。')
    }
  } finally {
    previewing.value = false
  }
}

async function runConfirm() {
  confirming.value = true
  errorMessage.value = ''
  successMessage.value = ''

  try {
    const result = await confirmRoster(selectedFile.value, Number(admissionYear.value))
    successMessage.value =
      `导入成功：${result.admissionYear} 届共 ${result.importedCount} 人，批次编号 ${result.batchId}。`
    resetPreview()
    selectedFile.value = null
    if (fileInput.value) {
      fileInput.value.value = ''
    }
  } catch (error) {
    if (error instanceof ApiError && error.data?.errors) {
      await showValidationErrors(error)
    } else {
      errorMessage.value = describeError(error, '导入失败，请稍后重试。')
    }
  } finally {
    confirming.value = false
  }
}
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">ROSTER IMPORT</p>
        <h1>名册导入</h1>
      </div>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage" class="notice notice-success" role="status">{{ successMessage }}</p>

    <section class="form-panel import-panel">
      <div class="section-title">
        <h2>上传名册</h2>
        <span>仅支持 .xlsx</span>
      </div>

      <div class="import-form">
        <label class="field">
          <span>入学届</span>
          <input v-model="admissionYear" type="number" min="1900" max="2100" step="1">
        </label>
        <label class="field">
          <span>名册文件</span>
          <input ref="fileInput" type="file" accept=".xlsx" @change="onFileChange">
          <small v-if="selectedFile">{{ selectedFile.name }}</small>
        </label>
      </div>

      <div class="import-actions">
        <button class="button button-primary" type="button" :disabled="!canPreview" @click="runPreview">
          {{ previewing ? '正在校验' : '预览校验' }}
        </button>
        <button class="button" type="button" :disabled="!canConfirm" @click="runConfirm">
          {{ confirming ? '正在导入' : '确认导入' }}
        </button>
      </div>

      <p class="muted-copy hint">
        预览只校验不写库；确认导入会重新校验，并把整批账号、档案和成功批次一次性写入。
      </p>
    </section>

    <section v-if="preview" ref="resultPanel" class="form-panel result-panel">
      <div class="section-title">
        <h2>校验结果</h2>
        <span>
          共 {{ preview.totalRows }} 行，可导入 {{ preview.validRows }} 行，
          错误 {{ preview.errors.length }} 处（{{ groupedErrors.length }} 类）
        </span>
      </div>

      <table v-if="groupedErrors.length" class="error-table">
        <thead>
          <tr>
            <th>Excel 行号</th><th>字段</th><th>原因</th><th class="error-count">处数</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(item, index) in groupedErrors" :key="index">
            <td>{{ item.rowsText }}</td>
            <td>{{ item.field }}</td>
            <td>{{ item.message }}</td>
            <td class="error-count">{{ item.count }}</td>
          </tr>
        </tbody>
      </table>
      <p v-else class="empty-state">没有发现错误。</p>
    </section>
  </main>
</template>

<style scoped>
.import-panel {
  margin-top: 20px;
}

.import-form {
  display: grid;
  grid-template-columns: 200px minmax(0, 1fr);
  gap: 18px;
}

.import-actions {
  display: flex;
  gap: 12px;
  margin-top: 22px;
}

.hint {
  margin-top: 18px;
  font-size: 12px;
}

.result-panel {
  margin-top: 20px;
}

.error-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.error-table th,
.error-table td {
  padding: 9px 10px;
  border-bottom: 1px solid #edf0ea;
  text-align: left;
  vertical-align: top;
}

.error-table th {
  color: #6f7a71;
  font-size: 12px;
  font-weight: 600;
}

.error-table td:first-child {
  width: 96px;
  color: #7b857d;
}

.error-table .error-count {
  width: 72px;
  text-align: right;
  color: #7b857d;
}

@media (max-width: 700px) {
  .import-form {
    grid-template-columns: 1fr;
  }
}
</style>