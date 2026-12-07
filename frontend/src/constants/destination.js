export const DESTINATION_TYPES = [
  { value: 'EMPLOYED', label: '就业' },
  { value: 'FURTHER_STUDY', label: '升学' },
  { value: 'UNEMPLOYED', label: '待业' },
]

export const SUBMISSION_STATUSES = [
  { value: 'PENDING', label: '待审核' },
  { value: 'RETURNED', label: '已退回' },
  { value: 'APPROVED', label: '已通过' },
]

const STATUS_LABELS = Object.fromEntries(SUBMISSION_STATUSES.map((item) => [item.value, item.label]))

export function destinationTypeLabel(value) {
  return DESTINATION_TYPES.find((item) => item.value === value)?.label ?? value ?? '—'
}

export function submissionStatusLabel(value) {
  return STATUS_LABELS[value] ?? value ?? '—'
}

export function submissionStatusClass(value) {
  return {
    PENDING: 'pill-pending',
    RETURNED: 'pill-returned',
    APPROVED: 'pill-approved',
  }[value] ?? ''
}

// 单位/院校、升学专业只接受汉字，与服务端 DestinationFieldRules 的规则保持一致。
const HAN_ONLY_PATTERN = /^[\u3400-\u4dbf\u4e00-\u9fff]+$/

export function isHanOnly(value) {
  return HAN_ONLY_PATTERN.test((value || '').trim())
}