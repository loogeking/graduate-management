import { request } from './client'

export function listAlumniCircle({
  page = 1,
  pageSize = 20,
  collegeId,
  majorId,
  graduationYear,
  destinationType,
} = {}) {
  const query = new URLSearchParams()
  query.set('page', String(page))
  query.set('pageSize', String(pageSize))
  if (collegeId) query.set('collegeId', String(collegeId))
  if (majorId) query.set('majorId', String(majorId))
  if (graduationYear) query.set('graduationYear', String(graduationYear))
  if (destinationType) query.set('destinationType', destinationType)
  return request(`/api/alumni-circle?${query.toString()}`)
}

export function getAlumniCircleFilters() {
  return request('/api/alumni-circle/filters')
}
