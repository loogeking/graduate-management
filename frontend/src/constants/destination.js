export const DESTINATION_TYPES = [
  { value: 'EMPLOYED', label: '就业' },
  { value: 'FURTHER_STUDY', label: '升学' },
  { value: 'UNEMPLOYED', label: '未就业' },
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