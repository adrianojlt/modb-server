import { validateMobileRedirect } from '../utils/authRedirects.js'

const SESSION_STORAGE_KEY = 'modb.auth.session'

function resolveApiBase() {
  const configured = (import.meta.env.VITE_API_BASE_URL || '/api')
    .trim()
    .replace(/\/+$/, '')

  if (!configured) {
    return '/api'
  }

  return configured.endsWith('/api') ? configured : `${configured}/api`
}

export const API_BASE = resolveApiBase()

export class ApiError extends Error {
  constructor(message, status, path = null, data = null) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.path = path
    this.data = data
  }
}

let authHandlers = {
  onSessionChange: null,
  onUnauthorized: null,
}

let refreshPromise = null

export function setAuthHandlers(handlers) {
  authHandlers = {
    onSessionChange: handlers?.onSessionChange ?? null,
    onUnauthorized: handlers?.onUnauthorized ?? null,
  }
}

export function getStoredSession() {
  try {
    const raw = localStorage.getItem(SESSION_STORAGE_KEY)
    if (!raw) {
      return null
    }
    const parsed = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object' || !parsed.accessToken) {
      return null
    }
    return parsed
  } catch {
    return null
  }
}

export function saveStoredSession(session) {
  try {
    if (!session || !session.accessToken) {
      localStorage.removeItem(SESSION_STORAGE_KEY)
      return
    }
    localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(session))
  } catch {
    // Ignore storage errors if quota or privacy mode prevents writing.
  }
}

export function clearStoredSession() {
  try {
    localStorage.removeItem(SESSION_STORAGE_KEY)
  } catch {
    // Ignore storage errors.
  }
}

export function buildGoogleAuthUrl(mobileRedirect) {
  const baseUrl = `${API_BASE}/oauth2/authorization/google`
  const validRedirect = validateMobileRedirect(mobileRedirect)

  if (!validRedirect) {
    return baseUrl
  }

  return `${baseUrl}?mobile_redirect=${encodeURIComponent(validRedirect)}`
}

export function getWebDeviceName() {
  if (typeof navigator === 'undefined') {
    return 'Web'
  }

  const ua = navigator.userAgent || ''
  let browser = 'Browser'
  if (/Edg\//i.test(ua)) browser = 'Edge'
  else if (/Chrome\//i.test(ua)) browser = 'Chrome'
  else if (/Firefox\//i.test(ua)) browser = 'Firefox'
  else if (/Safari\//i.test(ua)) browser = 'Safari'

  let os = ''
  if (/Android/i.test(ua)) os = 'Android'
  else if (/iPhone|iPad|iPod/i.test(ua)) os = 'iOS'
  else if (/Windows/i.test(ua)) os = 'Windows'
  else if (/Mac OS X/i.test(ua)) os = 'macOS'
  else if (/Linux/i.test(ua)) os = 'Linux'

  return os ? `${browser} (${os})` : browser
}

async function parseResponseBody(response) {
  if (response.status === 204) {
    return null
  }

  const contentType = response.headers.get('content-type') || ''
  if (contentType.includes('application/json')) {
    return response.json().catch(() => null)
  }

  const text = await response.text().catch(() => '')
  return text || null
}

function buildUrl(path) {
  if (/^https?:\/\//i.test(path)) {
    return path
  }
  const normalizedPath = path.startsWith('/') ? path : `/${path}`
  return `${API_BASE}${normalizedPath}`
}

async function refreshSession() {
  if (refreshPromise) {
    return refreshPromise
  }

  refreshPromise = (async () => {
    const current = getStoredSession()
    const refreshToken = current?.refreshToken

    if (!refreshToken) {
      clearStoredSession()
      authHandlers.onUnauthorized?.()
      throw new ApiError('Sessão expirada', 401)
    }

    const response = await fetch(buildUrl('/auth/refresh'), {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ refreshToken }),
    })

    const data = await parseResponseBody(response)

    if (!response.ok || !data?.accessToken) {
      if (response.status === 400 || response.status === 401 || response.status === 403) {
        clearStoredSession()
        authHandlers.onUnauthorized?.()
      }
      throw new ApiError(
        data?.message || 'Sessão expirada',
        response.status || 401,
        data?.path ?? null,
        data,
      )
    }

    const nextSession = {
      accessToken: data.accessToken,
      refreshToken: data.refreshToken,
      user: data.user,
    }
    saveStoredSession(nextSession)
    authHandlers.onSessionChange?.(nextSession)
    return nextSession
  })().finally(() => {
    refreshPromise = null
  })

  return refreshPromise
}

export async function apiRequest(path, options = {}) {
  const {
    method = 'GET',
    body,
    headers = {},
    signal,
    auth = true,
    _retried = false,
  } = options

  const requestHeaders = {
    Accept: 'application/json',
    ...headers,
  }

  let requestBody = body
  if (body !== undefined && body !== null && !(body instanceof FormData)) {
    requestHeaders['Content-Type'] = 'application/json'
    requestBody = JSON.stringify(body)
  }

  if (auth) {
    const session = getStoredSession()
    if (session?.accessToken) {
      requestHeaders.Authorization = `Bearer ${session.accessToken}`
    }
  }

  const response = await fetch(buildUrl(path), {
    method,
    headers: requestHeaders,
    body: requestBody,
    signal,
  })

  if (response.status === 401 && auth && !_retried) {
    await refreshSession()
    return apiRequest(path, { ...options, _retried: true })
  }

  const data = await parseResponseBody(response)

  if (!response.ok) {
    const message =
      (typeof data === 'object' && data?.message) ||
      (typeof data === 'string' && data) ||
      'O pedido falhou'
    throw new ApiError(message, response.status, data?.path ?? null, data)
  }

  return data
}

export const apiClient = {
  request: apiRequest,
  get: (path, options = {}) => apiRequest(path, { ...options, method: 'GET' }),
  post: (path, body, options = {}) =>
    apiRequest(path, { ...options, method: 'POST', body }),
  put: (path, body, options = {}) =>
    apiRequest(path, { ...options, method: 'PUT', body }),
  patch: (path, body, options = {}) =>
    apiRequest(path, { ...options, method: 'PATCH', body }),
  delete: (path, options = {}) =>
    apiRequest(path, { ...options, method: 'DELETE' }),
}
