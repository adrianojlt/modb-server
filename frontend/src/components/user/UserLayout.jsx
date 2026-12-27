import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext.jsx'
import { useTvAccess } from '../../hooks/useTvAccess.js'

const NAV_ITEMS = [
  { to: '/library', label: 'Biblioteca' },
  { to: '/search', label: 'Pesquisar' },
  { to: '/tv', label: 'TV', tvOnly: true },
  { to: '/link', label: 'Ligar TV' },
]

export default function UserLayout() {
  const navigate = useNavigate()
  const { user, isAdmin, logout } = useAuth()
  const hasTvAccess = useTvAccess()
  const navItems = NAV_ITEMS.filter((item) => hasTvAccess || !item.tvOnly)

  const handleLogout = () => {
    // Leaves the page in the same update that clears the session, so that UserRoute does not add a returnTo.
    void logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="min-h-screen bg-canvas text-text">
      <header className="sticky top-0 z-20 border-b border-border bg-surface/95 backdrop-blur">
        <div className="mx-auto flex w-full max-w-5xl flex-wrap items-center gap-x-4 gap-y-3 px-4 py-3 sm:px-6">
          <Link
            to="/"
            aria-label="MoDb"
            className="inline-flex items-center gap-0.5 rounded-lg border border-border bg-canvas px-2.5 py-1"
          >
            <span className="text-lg font-extrabold tracking-tight text-text">Mo</span>
            <span className="rounded bg-accent px-1 py-0.5 text-lg font-extrabold leading-none tracking-tight text-on-accent">
              Db
            </span>
          </Link>

          <nav
            className="order-last flex w-full items-center gap-1 md:order-none md:w-auto"
            aria-label="Navegação da área pessoal"
          >
            {navItems.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) =>
                  `flex-auto whitespace-nowrap rounded-lg px-2 py-2 text-center text-sm font-medium transition-colors md:flex-none md:px-3 ${
                    isActive
                      ? 'bg-accent/15 text-accent border border-accent/25'
                      : 'text-text-muted border border-transparent hover:bg-surface-elevated hover:text-text'
                  }`
                }
              >
                {item.label}
              </NavLink>
            ))}
          </nav>

          <div className="flex min-w-0 flex-1 items-center justify-end gap-2">
            {/* On a phone, the admin link leaves no room for the name. */}
            <span
              title={user?.email}
              className={`min-w-0 truncate text-xs text-text-muted ${isAdmin ? 'hidden sm:block' : ''}`}
            >
              {user?.displayName || user?.email}
            </span>
            {isAdmin && (
              <Link
                to="/admin"
                className="shrink-0 rounded-lg border border-border bg-canvas px-2.5 py-1.5 text-xs font-medium text-text transition-colors hover:border-border-strong"
              >
                Administração
              </Link>
            )}
            <button
              type="button"
              onClick={handleLogout}
              className="shrink-0 cursor-pointer rounded-lg border border-border px-2.5 py-1.5 text-xs font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text"
            >
              Terminar sessão
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto w-full max-w-5xl px-4 py-6 sm:px-6">
        <Outlet />
      </main>
    </div>
  )
}
