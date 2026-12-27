import { useAuth } from '../context/AuthContext.jsx'

/** Who sees the TV channels, in the menu and in the pages. It hides them, and is not a security barrier. */
export function useTvAccess() {
  return useAuth().isAdmin
}
