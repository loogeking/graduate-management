import { request } from './client'

export function listColleges({ includeDisabled = false } = {}) {
  const query = includeDisabled ? '?includeDisabled=true' : ''
  return request(`/api/colleges${query}`)
}

export function getCollege(id) {
  return request(`/api/colleges/${id}`)
}

export function createCollege(payload) {
  return request('/api/colleges', { method: 'POST', body: payload })
}

export function updateCollege(id, payload) {
  return request(`/api/colleges/${id}`, { method: 'PATCH', body: payload })
}

export function deleteCollege(id) {
  return request(`/api/colleges/${id}`, { method: 'DELETE' })
}

export function listMajors({ collegeId, includeDisabled = false } = {}) {
  const query = new URLSearchParams()
  if (collegeId) query.set('collegeId', String(collegeId))
  if (includeDisabled) query.set('includeDisabled', 'true')
  const suffix = query.size ? `?${query.toString()}` : ''
  return request(`/api/majors${suffix}`)
}

export function getMajor(id) {
  return request(`/api/majors/${id}`)
}

export function createMajor(payload) {
  return request('/api/majors', { method: 'POST', body: payload })
}

export function updateMajor(id, payload) {
  return request(`/api/majors/${id}`, { method: 'PATCH', body: payload })
}

export function deleteMajor(id) {
  return request(`/api/majors/${id}`, { method: 'DELETE' })
}