import { request } from './client'

export function listStudentProfiles({
  page = 1,
  pageSize = 20,
  collegeId,
  majorId,
  admissionYear,
  keyword,
  includeDeleted = false,
} = {}) {
  const query = new URLSearchParams()
  query.set('page', String(page))
  query.set('pageSize', String(pageSize))
  if (collegeId) query.set('collegeId', String(collegeId))
  if (majorId) query.set('majorId', String(majorId))
  if (admissionYear) query.set('admissionYear', String(admissionYear))
  if (keyword) query.set('keyword', keyword)
  if (includeDeleted) query.set('includeDeleted', 'true')
  return request(`/api/admin/student-profiles?${query.toString()}`)
}

export function getStudentProfile(id) {
  return request(`/api/admin/student-profiles/${id}`)
}

export function createStudentProfile(payload) {
  return request('/api/admin/student-profiles', { method: 'POST', body: payload })
}

export function updateStudentProfile(id, payload) {
  return request(`/api/admin/student-profiles/${id}`, { method: 'PATCH', body: payload })
}

export function deleteStudentProfile(id) {
  return request(`/api/admin/student-profiles/${id}`, { method: 'DELETE' })
}

export function getMyProfile() {
  return request('/api/me/profile')
}