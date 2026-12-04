import { request } from './client'

export function getDestinationEligibility() {
  return request('/api/me/destination-eligibility')
}

export function validateDestinationForm(payload) {
  return request('/api/me/destination-submissions/validate', {
    method: 'POST',
    body: payload,
  })
}

export function submitDestination(payload) {
  return request('/api/me/destination-submissions', {
    method: 'POST',
    body: payload,
  })
}

export function listMySubmissions() {
  return request('/api/me/destination-submissions')
}

export function getMyCurrentDestination() {
  return request('/api/me/current-destination')
}

export function getAdminCurrentDestination(studentId) {
  return request(`/api/admin/current-destinations/${studentId}`)
}

export function createAdminCurrentDestination(studentId, payload) {
  return request(`/api/admin/current-destinations/${studentId}`, {
    method: 'POST',
    body: payload,
  })
}

export function updateAdminCurrentDestination(studentId, payload) {
  return request(`/api/admin/current-destinations/${studentId}`, {
    method: 'PATCH',
    body: payload,
  })
}

export function deleteAdminCurrentDestination(studentId) {
  return request(`/api/admin/current-destinations/${studentId}`, { method: 'DELETE' })
}

export function listReviewSubmissions({
  status,
  collegeId,
  keyword,
  page = 1,
  pageSize = 20,
} = {}) {
  const query = new URLSearchParams()
  query.set('page', String(page))
  query.set('pageSize', String(pageSize))
  if (status) query.set('status', status)
  if (collegeId) query.set('collegeId', String(collegeId))
  if (keyword) query.set('keyword', keyword)
  return request(`/api/admin/destination-submissions?${query.toString()}`)
}

export function reviewSubmission(id, decision, comment) {
  return request(`/api/admin/destination-submissions/${id}/review`, {
    method: 'POST',
    body: { decision, comment: comment || null },
  })
}