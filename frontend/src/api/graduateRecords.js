import { request } from './client'

export function listGraduateRecords({
  page = 1,
  pageSize = 20,
  collegeId,
  majorId,
  graduationYear,
  destinationType,
  keyword,
} = {}) {
  const query = new URLSearchParams()
  query.set('page', String(page))
  query.set('pageSize', String(pageSize))
  if (collegeId) query.set('collegeId', String(collegeId))
  if (majorId) query.set('majorId', String(majorId))
  if (graduationYear) query.set('graduationYear', String(graduationYear))
  if (destinationType) query.set('destinationType', destinationType)
  if (keyword) query.set('keyword', keyword)
  return request(`/api/admin/graduate-records?${query.toString()}`)
}
