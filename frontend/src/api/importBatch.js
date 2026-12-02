import { request } from './client'

// 150 名学生要跑 150 次 BCrypt，默认 10 秒不够，上传类请求单独放宽。
const PREVIEW_TIMEOUT_MS = 120000
const CONFIRM_TIMEOUT_MS = 180000

function buildForm(file, admissionYear) {
  const form = new FormData()
  form.append('file', file)
  form.append('admissionYear', String(admissionYear))
  return form
}

export function previewRoster(file, admissionYear) {
  return request('/api/import-batches/preview', {
    method: 'POST',
    formData: buildForm(file, admissionYear),
    timeoutMs: PREVIEW_TIMEOUT_MS,
  })
}

export function confirmRoster(file, admissionYear) {
  return request('/api/import-batches/confirm', {
    method: 'POST',
    formData: buildForm(file, admissionYear),
    timeoutMs: CONFIRM_TIMEOUT_MS,
  })
}