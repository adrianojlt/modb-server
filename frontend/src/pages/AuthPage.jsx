import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { apiClient, buildGoogleAuthUrl } from '../api/client.js'
import MobileHandoffCard from '../components/MobileHandoffCard.jsx'
import PortalShell from '../components/PortalShell.jsx'
import Spinner from '../components/Spinner.jsx'
import { useAuth } from '../context/AuthContext.jsx'
import {
  buildMobileDeepLink,
  clearReturnTo,
  sanitizeReturnTo,
  saveReturnTo,
  validateMobileRedirect,
} from '../utils/authRedirects.js'

function GoogleIcon() {
  return (
    <svg className="h-5 w-5 shrink-0" viewBox="0 0 24 24" aria-hidden="true">
      <path
        fill="#4285F4"
        d="M23.49 12.27c0-.79-.07-1.54-.2-2.27H12v4.3h6.44a5.5 5.5 0 0 1-2.39 3.61v3h3.87c2.26-2.08 3.57-5.15 3.57-8.64Z"
      />
      <path
        fill="#34A853"
        d="M12 24c3.24 0 5.95-1.07 7.93-2.91l-3.87-3c-1.07.72-2.44 1.14-4.06 1.14-3.12 0-5.77-2.11-6.72-4.95H1.29v3.09A12 12 0 0 0 12 24Z"
      />
      <path
        fill="#FBBC05"
        d="M5.28 14.28A7.21 7.21 0 0 1 4.9 12c0-.79.14-1.56.38-2.28V6.63H1.29A12 12 0 0 0 0 12c0 1.94.46 3.77 1.29 5.37l3.99-3.09Z"
      />
      <path
        fill="#EA4335"
        d="M12 4.77c1.76 0 3.34.61 4.59 1.8l3.44-3.44C17.95 1.19 15.24 0 12 0A12 12 0 0 0 1.29 6.63l3.99 3.09c.95-2.84 3.6-4.95 6.72-4.95Z"
      />
    </svg>
  )
}

function mapAuthError(error, isRegister) {
  const status = error?.status
  const rawMessage = typeof error?.message === 'string' ? error.message.toLowerCase() : ''

  if (!isRegister && status === 401) {
    return 'Email ou palavra-passe incorretos.'
  }

  if (isRegister && status === 409) {
    return 'Já existe uma conta registada com este email.'
  }

  if (status === 400) {
    if (rawMessage.includes('email')) {
      return 'Introduz um endereço de email válido.'
    }
    if (rawMessage.includes('password')) {
      return 'A palavra-passe deve ter pelo menos 8 caracteres.'
    }
    return 'Verifica os dados introduzidos e tenta novamente.'
  }

  return 'Não foi possível concluir a autenticação. Tenta novamente.'
}

export default function AuthPage({ mode = 'login' }) {
  const isRegister = mode === 'register'
  const location = useLocation()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const { user, isAdmin, isAuthenticated, loading, login, register, issueMobileCode, logout } =
    useAuth()

  const mobileRedirect = validateMobileRedirect(searchParams.get('mobile_redirect'))
  const returnTo = sanitizeReturnTo(searchParams.get('returnTo'), null)

  const [googleEnabled, setGoogleEnabled] = useState(false)
  const [displayName, setDisplayName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [errorMessage, setErrorMessage] = useState('')

  const [handoffUrl, setHandoffUrl] = useState(null)
  const [handoffError, setHandoffError] = useState('')
  const [handoffNonce, setHandoffNonce] = useState(0)
  const handoffPromiseRef = useRef(null)

  useEffect(() => {
    setErrorMessage('')
  }, [mode])

  useEffect(() => {
    let cancelled = false
    const controller = new AbortController()

    apiClient
      .get('/auth/providers', { auth: false, signal: controller.signal })
      .then((data) => {
        if (!cancelled) {
          setGoogleEnabled(data?.googleEnabled === true)
        }
      })
      .catch(() => {
        if (!cancelled) {
          setGoogleEnabled(false)
        }
      })

    return () => {
      cancelled = true
      controller.abort()
    }
  }, [])

  useEffect(() => {
    if (loading || !isAuthenticated) {
      return
    }

    if (!mobileRedirect) {
      navigate(returnTo || (isAdmin ? '/admin' : '/'), { replace: true })
      return
    }

    let cancelled = false
    setHandoffError('')

    if (!handoffPromiseRef.current) {
      handoffPromiseRef.current = issueMobileCode()
    }

    handoffPromiseRef.current
      .then((data) => {
        if (cancelled) {
          return
        }
        const link = buildMobileDeepLink(mobileRedirect, data?.code)
        if (!link) {
          setHandoffError('Não foi possível gerar o código de retorno para a aplicação.')
          return
        }
        setHandoffUrl(link)
      })
      .catch((error) => {
        if (cancelled) {
          return
        }
        handoffPromiseRef.current = null
        if (error?.status !== 401) {
          setHandoffError('Não foi possível gerar o código de acesso. Tenta novamente.')
        }
      })

    return () => {
      cancelled = true
    }
  }, [
    loading,
    isAuthenticated,
    isAdmin,
    mobileRedirect,
    returnTo,
    navigate,
    issueMobileCode,
    handoffNonce,
  ])

  const handleRetryHandoff = () => {
    handoffPromiseRef.current = null
    setHandoffUrl(null)
    setHandoffError('')
    setHandoffNonce((n) => n + 1)
  }

  const handleSwitchAccount = async () => {
    handoffPromiseRef.current = null
    setHandoffUrl(null)
    setHandoffError('')
    await logout()
  }

  const handleGoogleLogin = () => {
    if (returnTo) {
      saveReturnTo(returnTo)
    } else {
      clearReturnTo()
    }
    window.location.assign(buildGoogleAuthUrl(mobileRedirect))
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    setErrorMessage('')

    const trimmedEmail = email.trim()
    if (!trimmedEmail || !trimmedEmail.includes('@')) {
      setErrorMessage('Introduz um endereço de email válido.')
      return
    }

    if (!password) {
      setErrorMessage('Introduz a tua palavra-passe.')
      return
    }

    if (isRegister && password.length < 8) {
      setErrorMessage('A palavra-passe deve ter pelo menos 8 caracteres.')
      return
    }

    setSubmitting(true)
    try {
      if (isRegister) {
        await register({ email: trimmedEmail, password, displayName })
      } else {
        await login({ email: trimmedEmail, password })
      }
    } catch (error) {
      setErrorMessage(mapAuthError(error, isRegister))
    } finally {
      setSubmitting(false)
    }
  }

  if (loading) {
    return (
      <PortalShell>
        <div className="flex flex-col items-center justify-center py-8 gap-3">
          <Spinner className="h-7 w-7 text-accent" />
          <p className="text-sm text-text-muted">A verificar sessão...</p>
        </div>
      </PortalShell>
    )
  }

  if (isAuthenticated && mobileRedirect) {
    return (
      <PortalShell title="Voltar para o MoDb">
        {handoffUrl ? (
          <MobileHandoffCard
            deepLink={handoffUrl}
            accountEmail={user?.email}
            onSwitchAccount={handleSwitchAccount}
          />
        ) : handoffError ? (
          <div className="space-y-4 text-center">
            <p className="rounded-xl border border-danger/30 bg-danger/10 px-4 py-3 text-sm text-danger">
              {handoffError}
            </p>
            <button
              type="button"
              onClick={handleRetryHandoff}
              className="w-full rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover cursor-pointer"
            >
              Tentar novamente
            </button>
            <button
              type="button"
              onClick={handleSwitchAccount}
              className="w-full rounded-xl border border-border px-4 py-2.5 text-sm font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text cursor-pointer"
            >
              Usar outra conta
            </button>
          </div>
        ) : (
          <div className="flex flex-col items-center justify-center py-8 gap-3">
            <Spinner className="h-7 w-7 text-accent" />
            <p className="text-sm text-text-muted">A preparar regresso à aplicação...</p>
          </div>
        )}
      </PortalShell>
    )
  }

  if (isAuthenticated) {
    return (
      <PortalShell>
        <div className="flex flex-col items-center justify-center py-8 gap-3">
          <Spinner className="h-7 w-7 text-accent" />
          <p className="text-sm text-text-muted">A redirecionar...</p>
        </div>
      </PortalShell>
    )
  }

  const contextHint = mobileRedirect
    ? 'Inicia sessão para continuar na aplicação MoDb.'
    : returnTo?.startsWith('/link')
      ? 'Inicia sessão para autorizar a tua TV.'
      : null

  return (
    <PortalShell
      title={isRegister ? 'Criar conta' : 'Iniciar sessão'}
      subtitle={contextHint || 'Sincroniza a tua conta entre telemóvel e TV.'}
    >
      <div className="mb-6 grid grid-cols-2 rounded-xl bg-canvas p-1 border border-border">
        <Link
          to={`/login${location.search}`}
          replace
          className={`rounded-lg py-2 text-center text-sm font-semibold transition-colors ${
            !isRegister
              ? 'bg-surface-elevated text-text shadow-sm'
              : 'text-text-muted hover:text-text'
          }`}
        >
          Entrar
        </Link>
        <Link
          to={`/register${location.search}`}
          replace
          className={`rounded-lg py-2 text-center text-sm font-semibold transition-colors ${
            isRegister
              ? 'bg-surface-elevated text-text shadow-sm'
              : 'text-text-muted hover:text-text'
          }`}
        >
          Criar conta
        </Link>
      </div>

      {googleEnabled && (
        <>
          <button
            type="button"
            onClick={handleGoogleLogin}
            className="flex w-full items-center justify-center gap-3 rounded-xl border border-border-strong bg-surface-elevated px-4 py-3 text-sm font-semibold text-text transition-colors hover:bg-border/60 cursor-pointer"
          >
            <GoogleIcon />
            <span>Continuar com Google</span>
          </button>

          <div className="my-5 flex items-center gap-3">
            <div className="h-px flex-1 bg-border" />
            <span className="text-xs uppercase tracking-wider text-text-subtle">ou</span>
            <div className="h-px flex-1 bg-border" />
          </div>
        </>
      )}

      <form onSubmit={handleSubmit} noValidate className="space-y-4">
        {isRegister && (
          <div>
            <label htmlFor="auth-name" className="mb-1.5 block text-sm font-medium text-text">
              Nome <span className="text-text-subtle font-normal">(opcional)</span>
            </label>
            <input
              id="auth-name"
              type="text"
              autoComplete="name"
              maxLength={120}
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              placeholder="O teu nome"
              className="w-full rounded-xl border border-border bg-canvas px-3.5 py-2.5 text-sm text-text placeholder:text-text-subtle focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25"
            />
          </div>
        )}

        <div>
          <label htmlFor="auth-email" className="mb-1.5 block text-sm font-medium text-text">
            Email
          </label>
          <input
            id="auth-email"
            type="email"
            autoComplete="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="nome@exemplo.com"
            className="w-full rounded-xl border border-border bg-canvas px-3.5 py-2.5 text-sm text-text placeholder:text-text-subtle focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25"
          />
        </div>

        <div>
          <label htmlFor="auth-password" className="mb-1.5 block text-sm font-medium text-text">
            Palavra-passe
          </label>
          <input
            id="auth-password"
            type="password"
            autoComplete={isRegister ? 'new-password' : 'current-password'}
            required
            minLength={isRegister ? 8 : undefined}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder={isRegister ? 'Mínimo de 8 caracteres' : 'A tua palavra-passe'}
            className="w-full rounded-xl border border-border bg-canvas px-3.5 py-2.5 text-sm text-text placeholder:text-text-subtle focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25"
          />
          {isRegister && (
            <p className="mt-1.5 text-xs text-text-subtle">Mínimo de 8 caracteres.</p>
          )}
        </div>

        {errorMessage && (
          <div
            role="alert"
            className="rounded-xl border border-danger/30 bg-danger/10 px-3.5 py-2.5 text-sm text-danger"
          >
            {errorMessage}
          </div>
        )}

        <button
          type="submit"
          disabled={submitting}
          className="mt-2 flex w-full items-center justify-center gap-2 rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active disabled:opacity-60 cursor-pointer"
        >
          {submitting && <Spinner className="h-4 w-4 text-on-accent" />}
          <span>
            {submitting
              ? isRegister
                ? 'A criar conta...'
                : 'A entrar...'
              : isRegister
                ? 'Criar conta'
                : 'Entrar'}
          </span>
        </button>
      </form>
    </PortalShell>
  )
}
