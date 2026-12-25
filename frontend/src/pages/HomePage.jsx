import { Link, Navigate, useNavigate } from 'react-router-dom'
import PortalShell from '../components/PortalShell.jsx'
import Spinner from '../components/Spinner.jsx'
import { useAuth } from '../context/AuthContext.jsx'

export default function HomePage() {
  const navigate = useNavigate()
  const { user, isAdmin, isAuthenticated, loading, logout } = useAuth()

  if (loading) {
    return (
      <PortalShell>
        <div className="flex flex-col items-center justify-center py-8 gap-3">
          <Spinner className="h-7 w-7 text-accent" />
          <p className="text-sm text-text-muted">A carregar...</p>
        </div>
      </PortalShell>
    )
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />
  }

  if (isAdmin) {
    return <Navigate to="/admin" replace />
  }

  const handleLogout = async () => {
    await logout()
    navigate('/login', { replace: true })
  }

  return (
    <PortalShell
      title="A tua conta MoDb"
      subtitle="Sincronização ativa entre os teus dispositivos."
    >
      <div className="space-y-6">
        <div className="rounded-xl border border-border bg-canvas p-4">
          <div className="flex items-start justify-between gap-3">
            <div className="min-w-0">
              <p className="truncate text-base font-semibold text-text">
                {user?.displayName || 'Utilizador MoDb'}
              </p>
              <p className="truncate text-sm text-text-muted">{user?.email}</p>
            </div>
            <span className="shrink-0 rounded-full border border-success/30 bg-success/10 px-2.5 py-0.5 text-xs font-medium text-success">
              Conta ativa
            </span>
          </div>
        </div>

        <div className="space-y-3">
          <Link
            to="/link"
            className="flex w-full items-center justify-center gap-2 rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active"
          >
            <svg className="h-5 w-5" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <rect
                x="3"
                y="4"
                width="18"
                height="13"
                rx="2"
                stroke="currentColor"
                strokeWidth="2"
              />
              <path
                d="M8 21h8M12 17v4"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
              />
            </svg>
            <span>Ligar TV</span>
          </Link>
          <p className="text-center text-xs text-text-muted">
            Introduz o código apresentado na tua Android TV ou Box para iniciar sessão.
          </p>
        </div>

        <div className="border-t border-border pt-4">
          <button
            type="button"
            onClick={handleLogout}
            className="w-full rounded-xl border border-border px-4 py-2.5 text-sm font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text cursor-pointer"
          >
            Terminar sessão
          </button>
        </div>
      </div>
    </PortalShell>
  )
}
