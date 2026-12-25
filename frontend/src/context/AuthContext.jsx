import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from 'react'
import {
  apiClient,
  clearStoredSession,
  getStoredSession,
  getWebDeviceName,
  saveStoredSession,
  setAuthHandlers,
} from '../api/client.js'

export const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [session, setSessionState] = useState(() => getStoredSession())
  const [loading, setLoading] = useState(() => Boolean(getStoredSession()?.accessToken))

  const setSession = useCallback((nextSession) => {
    if (!nextSession || !nextSession.accessToken) {
      clearStoredSession()
      setSessionState(null)
      return
    }

    const normalized = {
      accessToken: nextSession.accessToken,
      refreshToken: nextSession.refreshToken ?? null,
      user: nextSession.user ?? null,
    }
    saveStoredSession(normalized)
    setSessionState(normalized)
  }, [])

  const clearSession = useCallback(() => {
    clearStoredSession()
    setSessionState(null)
  }, [])

  useEffect(() => {
    setAuthHandlers({
      onSessionChange: (updated) => {
        setSessionState(updated)
      },
      onUnauthorized: () => {
        setSessionState(null)
      },
    })

    return () => {
      setAuthHandlers(null)
    }
  }, [])

  useEffect(() => {
    const stored = getStoredSession()
    if (!stored?.accessToken) {
      setLoading(false)
      return
    }

    let cancelled = false
    const controller = new AbortController()

    apiClient
      .get('/auth/me', { signal: controller.signal })
      .then((userData) => {
        if (cancelled) {
          return
        }
        const latest = getStoredSession()
        if (!latest?.accessToken) {
          setSessionState(null)
          return
        }
        const updated = { ...latest, user: userData }
        saveStoredSession(updated)
        setSessionState(updated)
      })
      .catch((error) => {
        if (cancelled || error?.name === 'AbortError') {
          return
        }
        if (error?.status === 401 || error?.status === 403) {
          clearSession()
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false)
        }
      })

    return () => {
      cancelled = true
      controller.abort()
    }
  }, [clearSession])

  const login = useCallback(
    async ({ email, password }) => {
      const data = await apiClient.post(
        '/auth/login',
        {
          email: email.trim(),
          password,
          deviceType: 'WEB',
          deviceName: getWebDeviceName(),
        },
        { auth: false },
      )
      setSession(data)
      return data
    },
    [setSession],
  )

  const register = useCallback(
    async ({ email, password, displayName }) => {
      const payload = {
        email: email.trim(),
        password,
        deviceType: 'WEB',
        deviceName: getWebDeviceName(),
      }
      if (displayName && displayName.trim()) {
        payload.displayName = displayName.trim()
      }

      const data = await apiClient.post('/auth/register', payload, { auth: false })
      setSession(data)
      return data
    },
    [setSession],
  )

  const exchangeCode = useCallback(
    async (code) => {
      const data = await apiClient.post(
        '/auth/exchange',
        {
          code,
          deviceType: 'WEB',
          deviceName: getWebDeviceName(),
        },
        { auth: false },
      )
      setSession(data)
      return data
    },
    [setSession],
  )

  const issueMobileCode = useCallback(async () => {
    return apiClient.post('/auth/exchange/issue', null, { auth: true })
  }, [])

  const logout = useCallback(async () => {
    const current = getStoredSession()
    clearSession()

    if (current?.refreshToken) {
      try {
        await apiClient.post(
          '/auth/logout',
          { refreshToken: current.refreshToken },
          { auth: false },
        )
      } catch {
        // Session is already cleared locally; ignore network or expiry errors.
      }
    }
  }, [clearSession])

  const user = session?.user ?? null
  const isAuthenticated = Boolean(session?.accessToken && user)
  const isAdmin = user?.role === 'ADMIN'

  const value = useMemo(
    () => ({
      user,
      isAdmin,
      isAuthenticated,
      loading,
      login,
      register,
      exchangeCode,
      issueMobileCode,
      logout,
      setSession,
    }),
    [
      user,
      isAdmin,
      isAuthenticated,
      loading,
      login,
      register,
      exchangeCode,
      issueMobileCode,
      logout,
      setSession,
    ],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider')
  }
  return context
}
