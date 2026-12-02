const requestTimeoutMs = 10000

export class ApiError extends Error {
  constructor(message, { status, code, data } = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.data = data
  }
}

async function fetchJson(path, options = {}, timeoutMs = requestTimeoutMs) {
  const controller = new AbortController()
  const timeout = window.setTimeout(() => controller.abort(), timeoutMs)

  try {
    const response = await fetch(path, {
      credentials: 'same-origin',
      cache: 'no-store',
      ...options,
      signal: controller.signal,
    })
    const payload = await response.json().catch(() => null)

    if (!response.ok) {
      const fallback = response.status === 0
        ? '请求未发出，请检查网络连接'
        : `请求失败（HTTP ${response.status}），请稍后重试`
      throw new ApiError(payload?.message || fallback, {
        status: response.status,
        code: payload?.code,
        data: payload?.data,
      })
    }

    if (!payload || typeof payload.code !== 'string') {
      throw new ApiError('服务端返回的数据格式错误。', { status: response.status })
    }

    return payload
  } catch (error) {
    if (error.name === 'AbortError') {
      throw new ApiError('连接超时，请检查后端服务后重试。')
    }
    if (error instanceof TypeError) {
      throw new ApiError('连接后端失败，请确认前后端服务均已启动。')
    }
    throw error
  } finally {
    window.clearTimeout(timeout)
  }
}

async function getCsrfToken() {
  await fetchJson('/api/auth/csrf')
  const cookie = document.cookie
    .split(';')
    .map((part) => part.trim())
    .find((part) => part.startsWith('XSRF-TOKEN='))

  if (!cookie) {
    throw new ApiError('安全校验令牌未生成，请刷新页面后重试。')
  }

  return decodeURIComponent(cookie.slice('XSRF-TOKEN='.length))
}

export async function request(path, { method = 'GET', body, formData, timeoutMs } = {}) {
  const headers = { Accept: 'application/json' }
  const options = { method, headers }

  if (formData !== undefined) {
    options.body = formData
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    options.body = JSON.stringify(body)
  }

  if (!['GET', 'HEAD', 'OPTIONS'].includes(method.toUpperCase())) {
    headers['X-XSRF-TOKEN'] = await getCsrfToken()
  }

  const response = await fetchJson(path, options, timeoutMs)
  if (response.code !== 'OK') {
    throw new ApiError(response.message || '请求未完成。', {
      code: response.code,
      data: response.data,
    })
  }
  return response.data
}

export async function getHealth() {
  return request('/api/health')
}

export async function login(credentials) {
  return request('/api/auth/login', { method: 'POST', body: credentials })
}

export async function logout() {
  return request('/api/auth/logout', { method: 'POST' })
}

export async function getCurrentUser() {
  return request('/api/auth/me')
}

export async function createAdminUser(payload) {
  return request('/api/admin/users', { method: 'POST', body: payload })
}

export async function getColleges({ includeDisabled = false } = {}) {
  const query = includeDisabled ? '?includeDisabled=true' : ''
  return request(`/api/colleges${query}`)
}

export async function createCollege(payload) {
  return request('/api/colleges', { method: 'POST', body: payload })
}

export async function updateCollege(id, payload) {
  return request(`/api/colleges/${id}`, { method: 'PATCH', body: payload })
}

export async function getMajors({ collegeId, includeDisabled = false } = {}) {
  const query = new URLSearchParams()
  if (collegeId) query.set('collegeId', collegeId)
  if (includeDisabled) query.set('includeDisabled', 'true')
  const suffix = query.size ? `?${query.toString()}` : ''
  return request(`/api/majors${suffix}`)
}

export async function createMajor(payload) {
  return request('/api/majors', { method: 'POST', body: payload })
}

export async function updateMajor(id, payload) {
  return request(`/api/majors/${id}`, { method: 'PATCH', body: payload })
}
