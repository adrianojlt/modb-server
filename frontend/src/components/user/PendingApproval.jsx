import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext.jsx'
import PortalShell from '../PortalShell.jsx'

/** Takes the place of the web area while the account waits. The server is what refuses the requests. */
export default function PendingApproval() {
  const navigate = useNavigate()
  const { user, logout } = useAuth()

  const handleLogout = () => {
    // Leaves the page in the same update that clears the session, so that UserRoute does not add a returnTo.
    void logout()
    navigate('/login', { replace: true })
  }

  return (
    <PortalShell
      title="Conta a aguardar aprovação"
      subtitle="A área web abre quando um administrador aprovar o teu registo."
    >
      <div className="space-y-5">
        <div className="rounded-xl border border-border bg-canvas p-4 text-sm">
          <p className="break-words font-medium text-text">{user.email}</p>
          <p className="mt-1 text-text-muted">
            A tua conta já funciona na app MoDb, com sincronização.
          </p>
        </div>

        <div className="space-y-2.5">
          <Link
            to="/link"
            className="flex w-full items-center justify-center rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active"
          >
            Ligar TV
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
