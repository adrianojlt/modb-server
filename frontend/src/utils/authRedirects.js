const RETURN_TO_STORAGE_KEY = 'modb.auth.returnTo'

export const ALLOWED_MOBILE_REDIRECTS = new Set([
  'modb://auth',
  'modb-debug://auth',
])

const BLOCKED_RETURN_PATHS = new Set([
  '/login',
  '/register',
  '/auth/callback',
])

export function validateMobileRedirect(candidate) {
  if (typeof candidate !== 'string') {
    return null
  }

  const trimmed = candidate.trim()

  if (!ALLOWED_MOBILE_REDIRECTS.has(trimmed)) {
    return null
  }

  return trimmed
}

export function buildMobileDeepLink(mobileRedirect, code) {
  const validRedirect = validateMobileRedirect(mobileRedirect)

  if (!validRedirect || !code) {
    return null
  }

  return `${validRedirect}?code=${encodeURIComponent(code)}`
}

export function sanitizeReturnTo(candidate, fallback = null) {
  if (typeof candidate !== 'string') {
    return fallback
  }

  let trimmed = candidate.trim()

  if (!trimmed.startsWith('/') || trimmed.startsWith('//')) {
    return fallback
  }

  if (trimmed === '/portal') {
    trimmed = '/'
  } else if (trimmed.startsWith('/portal/')) {
    trimmed = trimmed.slice('/portal'.length)
  }

  const pathname = trimmed.split(/[?#]/)[0]

  if (BLOCKED_RETURN_PATHS.has(pathname)) {
    return fallback
  }

  return trimmed
}

export function saveReturnTo(path) {
  const safePath = sanitizeReturnTo(path, null)

  try {
    if (safePath) {
      sessionStorage.setItem(RETURN_TO_STORAGE_KEY, safePath)
    } else {
      sessionStorage.removeItem(RETURN_TO_STORAGE_KEY)
    }
  } catch {
    // Ignore storage access failures in restricted browser modes.
  }
}

export function clearReturnTo() {
  try {
    sessionStorage.removeItem(RETURN_TO_STORAGE_KEY)
  } catch {
    // Ignore storage access failures in restricted browser modes.
  }
}

export function consumeReturnTo(fallback = null) {
  try {
    const stored = sessionStorage.getItem(RETURN_TO_STORAGE_KEY)
    sessionStorage.removeItem(RETURN_TO_STORAGE_KEY)
    return sanitizeReturnTo(stored, fallback)
  } catch {
    return fallback
  }
}
