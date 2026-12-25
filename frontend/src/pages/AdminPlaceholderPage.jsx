import { Link, Navigate, useNavigate } from 'react-router-dom'
import PortalShell from '../components/PortalShell.jsx'
import Spinner from '../components/Spinner.jsx'
import { useAuth } from '../context/AuthContext.jsx'

export default function AdminPlaceholderPage() {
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
    return <Navigate to="/login?returnTo=%2Fadmin" replace />
  }

  if (!isAdmin) {
    return <Navigate to="/" replace />
  }

  const handleLogout = async () => {
    await logout()
    navigate('/login', { replace: true })
  }

  return (
    <PortalShell
      title="MoDb Backoffice"
      subtitle="Área de administração."
    >
      <div className="space-y-5">
        <div className="rounded-xl border border-border bg-canvas p-4">
          <div className="flex items-start justify-between gap-3">
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-text">
                {user?.displayName || 'Administrador'}
              </p>
              <p className="truncate text-xs text-text-muted">{user?.email}</p>
            </div>
            <span className="shrink-0 rounded-full border border-accent/30 bg-accent/15 px-2.5 py-0.5 text-xs font-semibold text-accent">
              ADMIN
            </span>
          </div>
        </div>

        <p className="text-sm text-text-muted">
          O painel de administração (métricas, eventos e utilizadores) será disponibilizado na próxima fase.
        </p>

        <div className="space-y-2.5">
          <Link
            to="/link"
            className="flex w-full items-center justify-center rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover"
          >
            Ligar TV
          </Link>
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
