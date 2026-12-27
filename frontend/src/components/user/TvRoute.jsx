import { Navigate, Outlet } from 'react-router-dom'
import { useTvAccess } from '../../hooks/useTvAccess.js'

/** Goes inside UserRoute, which already took care of the session. */
export default function TvRoute() {
  return useTvAccess() ? <Outlet /> : <Navigate to="/library" replace />
}
