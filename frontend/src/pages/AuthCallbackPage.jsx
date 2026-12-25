import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import MobileHandoffCard from '../components/MobileHandoffCard.jsx'
import PortalShell from '../components/PortalShell.jsx'
import Spinner from '../components/Spinner.jsx'
import { useAuth } from '../context/AuthContext.jsx'
import {
  buildMobileDeepLink,
  consumeReturnTo,
  validateMobileRedirect,
} from '../utils/authRedirects.js'

const inflightExchanges = new Map()

function exchangeCodeOnce(code, exchangeFn) {
  if (!inflightExchanges.has(code)) {
    const promise = exchangeFn(code).finally(() => {
      setTimeout(() => inflightExchanges.delete(code), 30_000)
    })
    inflightExchanges.set(code, promise)
  }
  return inflightExchanges.get(code)
}

export default function AuthCallbackPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const { exchangeCode } = useAuth()

  const errorParam = searchParams.get('error')
  const code = searchParams.get('code')
  const mobileRedirect = validateMobileRedirect(searchParams.get('mobile_redirect'))
  const mobileDeepLink = code && mobileRedirect ? buildMobileDeepLink(mobileRedirect, code) : null

  const [exchangeError, setExchangeError] = useState('')

  useEffect(() => {
    if (errorParam || !code || mobileDeepLink) {
      return
    }

    let cancelled = false

    exchangeCodeOnce(code, exchangeCode)
      .then((authData) => {
        if (cancelled) {
          return
        }
        const returnTo = consumeReturnTo(null)
        const fallback = authData?.user?.role === 'ADMIN' ? '/admin' : '/'
        navigate(returnTo || fallback, { replace: true })
      })
      .catch(() => {
        if (!cancelled) {
          setExchangeError(
            'O código de autenticação é inválido ou expirou. Tenta iniciar sessão novamente.',
          )
        }
      })

    return () => {
      cancelled = true
    }
  }, [code, errorParam, mobileDeepLink, exchangeCode, navigate])

  const loginLink = mobileRedirect
    ? `/login?mobile_redirect=${encodeURIComponent(mobileRedirect)}`
    : '/login'

  if (errorParam) {
    return (
      <PortalShell title="Falha na autenticação">
        <div className="space-y-5 text-center">
          <p className="rounded-xl border border-danger/30 bg-danger/10 px-4 py-3 text-sm text-danger">
            A autenticação com o Google falhou ou foi cancelada.
          </p>
          <Link
            to={loginLink}
            className="flex w-full items-center justify-center rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover"
          >
            Voltar ao início de sessão
          </Link>
        </div>
      </PortalShell>
    )
  }

  if (!code) {
    return (
      <PortalShell title="Autenticação inválida">
        <div className="space-y-5 text-center">
          <p className="rounded-xl border border-danger/30 bg-danger/10 px-4 py-3 text-sm text-danger">
            Código de autenticação em falta.
          </p>
          <Link
            to={loginLink}
            className="flex w-full items-center justify-center rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover"
          >
            Voltar ao início de sessão
          </Link>
        </div>
      </PortalShell>
    )
  }

  if (mobileDeepLink) {
    return (
      <PortalShell title="Voltar para o MoDb">
        <MobileHandoffCard deepLink={mobileDeepLink} />
      </PortalShell>
    )
  }

  if (exchangeError) {
    return (
      <PortalShell title="Falha na autenticação">
        <div className="space-y-5 text-center">
          <p className="rounded-xl border border-danger/30 bg-danger/10 px-4 py-3 text-sm text-danger">
            {exchangeError}
          </p>
          <Link
            to={loginLink}
            className="flex w-full items-center justify-center rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover"
          >
            Voltar ao início de sessão
          </Link>
        </div>
      </PortalShell>
    )
  }

  return (
    <PortalShell title="A iniciar sessão">
      <div className="flex flex-col items-center justify-center py-8 gap-3">
        <Spinner className="h-7 w-7 text-accent" />
        <p className="text-sm text-text-muted">A concluir autenticação...</p>
      </div>
    </PortalShell>
  )
}
