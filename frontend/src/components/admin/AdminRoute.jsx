import { Link, Navigate, Outlet, useLocation, useNavigate } from 'react-router-dom'
import PortalShell from '../PortalShell.jsx'
import Spinner from '../Spinner.jsx'
import { useAuth } from '../../context/AuthContext.jsx'

export default function AdminRoute() {
  const location = useLocation()
  const navigate = useNavigate()
  const { user, isAdmin, isAuthenticated, loading, logout } = useAuth()

  if (loading) {
    return (
      <PortalShell>
        <div className="flex flex-col items-center justify-center gap-3 py-8">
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

  if (!isAdmin) {
    const handleLogout = async () => {
      await logout()
      navigate('/login', { replace: true })
    }

    return (
      <PortalShell
        title="Acesso restrito"
        subtitle="Esta área é exclusiva para administradores do MoDb."
      >
        <div className="space-y-5">
          <div className="rounded-xl border border-danger/30 bg-danger/10 p-4">
            <div className="flex items-start gap-3">
              <svg
                className="mt-0.5 h-5 w-5 shrink-0 text-danger"
                viewBox="0 0 24 24"
                fill="none"
                aria-hidden="true"
              >
                <circle cx="12" cy="12" r="9" stroke="currentColor" strokeWidth="2" />
                <path
                  d="M12 8v5M12 16.5h.01"
                  stroke="currentColor"
                  strokeWidth="2"
                  strokeLinecap="round"
                />
              </svg>
              <div className="min-w-0 text-sm">
                <p className="font-medium text-danger">Sem permissão de administrador</p>
                <p className="mt-1 text-xs text-text-muted">
                  A conta <span className="font-medium text-text">{user?.email}</span> não tem
                  acesso ao backoffice.
                </p>
              </div>
            </div>
          </div>

          <div className="space-y-2.5">
            <Link
              to="/link"
              className="flex w-full items-center justify-center rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active"
            >
              Ligar TV
            </Link>
            <Link
              to="/"
              className="flex w-full items-center justify-center rounded-xl border border-border bg-canvas px-4 py-2.5 text-sm font-medium text-text transition-colors hover:border-border-strong"
            >
              Voltar
            </Link>
            <button
              type="button"
              onClick={handleLogout}
              className="w-full cursor-pointer rounded-xl border border-border px-4 py-2.5 text-sm font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text"
            >
              Terminar sessão
            </button>
          </div>
        </div>
      </PortalShell>
    )
  }

  return <Outlet />
}
