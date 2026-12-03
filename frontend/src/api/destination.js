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