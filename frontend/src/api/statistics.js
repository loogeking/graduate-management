import { request } from './client'

export function getDestinationStatistics({ collegeId, majorId, graduationYear } = {}) {
  const query = new URLSearchParams()
  if (collegeId) query.set('collegeId', String(collegeId))
  if (majorId) query.set('majorId', String(majorId))
  if (graduationYear) query.set('graduationYear', String(graduationYear))
  const suffix = query.size ? `?${query.toString()}` : ''
  return request(`/api/admin/statistics/destinations${suffix}`)
}
