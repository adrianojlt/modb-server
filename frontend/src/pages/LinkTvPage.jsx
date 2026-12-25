import { useEffect, useState } from 'react'
import { Link, Navigate, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { apiClient } from '../api/client.js'
import PortalShell from '../components/PortalShell.jsx'
import Spinner from '../components/Spinner.jsx'
import { useAuth } from '../context/AuthContext.jsx'
import {
  cleanDeviceCode,
  formatDeviceCode,
  isCompleteDeviceCode,
} from '../utils/deviceCode.js'

function mapApproveError(error) {
  const status = error?.status
  const rawMessage = typeof error?.message === 'string' ? error.message.toLowerCase() : ''

  if (status === 400 && rawMessage.includes('already been used')) {
    return 'Este código já foi utilizado. Gera um novo código na tua TV.'
  }

  if (status === 400 || status === 404) {
    return 'Código inválido ou expirado. Verifica o código na tua TV e tenta novamente.'
  }

  return 'Não foi possível autorizar a TV. Tenta novamente.'
}

export default function LinkTvPage() {
  const location = useLocation()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const { user, isAdmin, isAuthenticated, loading, logout } = useAuth()

  const queryCode = searchParams.get('code') || ''
  const [codeInput, setCodeInput] = useState(() => formatDeviceCode(queryCode))
  const [submitting, setSubmitting] = useState(false)
  const [errorMessage, setErrorMessage] = useState('')
  const [approvedDevice, setApprovedDevice] = useState(null)

  useEffect(() => {
    if (queryCode) {
      setCodeInput(formatDeviceCode(queryCode))
    }
  }, [queryCode])

  if (loading) {
    return (
      <PortalShell title="Ligar TV">
        <div className="flex flex-col items-center justify-center py-8 gap-3">
          <Spinner className="h-7 w-7 text-accent" />
          <p className="text-sm text-text-muted">A verificar sessão...</p>
        </div>
      </PortalShell>
    )
  }

  if (!isAuthenticated) {
    const returnTo = `${location.pathname}${location.search}`
    return <Navigate to={`/login?returnTo=${encodeURIComponent(returnTo)}`} replace />
  }

  const handleCodeChange = (event) => {
    setErrorMessage('')
    setCodeInput(formatDeviceCode(event.target.value))
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    setErrorMessage('')

    if (!isCompleteDeviceCode(codeInput)) {
      setErrorMessage('Introduz o código completo de 6 caracteres.')
      return
    }

    const formatted = formatDeviceCode(codeInput)
    setSubmitting(true)
    try {
      const response = await apiClient.post('/auth/device/approve', {
        userCode: formatted,
      })
      setApprovedDevice(response || { status: 'approved' })
    } catch (error) {
      setErrorMessage(mapApproveError(error))
    } finally {
      setSubmitting(false)
    }
  }

  const handleLinkAnother = () => {
    setApprovedDevice(null)
    setCodeInput('')
    setErrorMessage('')
  }

  const handleSwitchAccount = () => {
    const clean = cleanDeviceCode(codeInput)
    const nextReturn = clean
      ? `/link?code=${encodeURIComponent(formatDeviceCode(clean))}`
      : '/link'
    void logout()
    navigate(`/login?returnTo=${encodeURIComponent(nextReturn)}`, { replace: true })
  }

  if (approvedDevice) {
    const deviceLabel = [approvedDevice.deviceName, approvedDevice.deviceType]
      .filter(Boolean)
      .join(' - ')

    return (
      <PortalShell title="TV ligada">
        <div className="space-y-5 text-center">
          <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-success/15 text-success">
            <svg className="h-7 w-7" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path
                d="M5 13l4 4L19 7"
                stroke="currentColor"
                strokeWidth="2.5"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
          </div>

          <div className="space-y-1.5">
            <h2 className="text-lg font-semibold text-text">
              TV ligada com sucesso! Podes fechar esta página.
            </h2>
            {deviceLabel && (
              <p className="text-sm text-text-muted">Dispositivo: {deviceLabel}</p>
            )}
          </div>

          <div className="pt-2 space-y-2.5">
            <button
              type="button"
              onClick={handleLinkAnother}
              className="w-full rounded-xl border border-border-strong bg-surface-elevated px-4 py-3 text-sm font-semibold text-text transition-colors hover:bg-border/60 cursor-pointer"
            >
              Ligar outra TV
            </button>
            <Link
              to={isAdmin ? '/admin' : '/'}
              className="block w-full rounded-xl px-4 py-2.5 text-sm font-medium text-text-muted transition-colors hover:text-text"
            >
              {isAdmin ? 'Ir para o painel de administração' : 'Voltar à minha conta'}
            </Link>
          </div>
        </div>
      </PortalShell>
    )
  }

  return (
    <PortalShell
      title="Ligar TV"
      subtitle="Introduz o código de 6 caracteres apresentado no ecrã da tua Android TV ou Box."
      footer={
        <div className="flex items-center justify-center gap-2">
          <span>Sessão: {user?.displayName || user?.email}</span>
          <span>|</span>
          <button
            type="button"
            onClick={handleSwitchAccount}
            className="text-text-muted underline-offset-2 hover:text-text hover:underline cursor-pointer"
          >
            Trocar conta
          </button>
        </div>
      }
    >
      <form onSubmit={handleSubmit} noValidate className="space-y-5">
        <div>
          <label
            htmlFor="device-code"
            className="mb-2 block text-center text-xs font-semibold uppercase tracking-wider text-text-muted"
          >
            Código do dispositivo
          </label>
          <input
            id="device-code"
            type="text"
            inputMode="text"
            autoCapitalize="characters"
            autoComplete="one-time-code"
            autoCorrect="off"
            spellCheck={false}
            maxLength={7}
            value={codeInput}
            onChange={handleCodeChange}
            placeholder="ABC-123"
            className="w-full rounded-xl border border-border-strong bg-canvas px-4 py-4 text-center font-mono text-3xl font-bold tracking-[0.22em] text-text placeholder:text-text-subtle/50 focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25"
          />
        </div>

        {errorMessage && (
          <div
            role="alert"
            className="rounded-xl border border-danger/30 bg-danger/10 px-3.5 py-2.5 text-center text-sm text-danger"
          >
            {errorMessage}
          </div>
        )}

        <button
          type="submit"
          disabled={submitting || !isCompleteDeviceCode(codeInput)}
          className="flex w-full items-center justify-center gap-2 rounded-xl bg-accent px-4 py-3.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active disabled:opacity-50 cursor-pointer disabled:cursor-not-allowed"
        >
          {submitting && <Spinner className="h-4 w-4 text-on-accent" />}
          <span>{submitting ? 'A autorizar...' : 'Autorizar TV'}</span>
        </button>

        <div className="text-center">
          <Link
            to={isAdmin ? '/admin' : '/'}
            className="text-xs font-medium text-text-muted transition-colors hover:text-text"
          >
            {isAdmin ? 'Ir para o painel de administração' : 'Voltar à minha conta'}
          </Link>
        </div>
      </form>
    </PortalShell>
  )
}
