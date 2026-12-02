import { request } from './client'

export function listAdmins({ collegeId, includeDisabled = false } = {}) {
  const query = new URLSearchParams()
  if (collegeId) query.set('collegeId', String(collegeId))
  if (includeDisabled) query.set('includeDisabled', 'true')
  const suffix = query.size ? `?${query.toString()}` : ''
  return request(`/api/admin/users${suffix}`)
}

export function getAdmin(id) {
  return request(`/api/admin/users/${id}`)
}

export function createAdmin(payload) {
  return request('/api/admin/users', { method: 'POST', body: payload })
}

export function updateAdmin(id, payload) {
  return request(`/api/admin/users/${id}`, { method: 'PATCH', body: payload })
}

export function deleteAdmin(id) {
  return request(`/api/admin/users/${id}`, { method: 'DELETE' })
}