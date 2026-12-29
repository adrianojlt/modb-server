import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext.jsx'
import PortalShell from '../PortalShell.jsx'
import Spinner from '../Spinner.jsx'
import PendingApproval from './PendingApproval.jsx'

export default function UserRoute() {
  const location = useLocation()
  const { user, isAuthenticated, loading } = useAuth()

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
    // The login already sends each role to its start page. A returnTo of "/" would keep admins out of the backoffice.
    if (location.pathname === '/') {
      return <Navigate to="/login" replace />
    }

    const returnTo = `${location.pathname}${location.search}`
    return <Navigate to={`/login?returnTo=${encodeURIComponent(returnTo)}`} replace />
  }

  if (user.role === 'PENDING') {
    return <PendingApproval />
  }

  return <Outlet />
}
