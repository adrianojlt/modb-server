import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext.jsx'

const NAV_ITEMS = [
  {
    to: '/admin',
    label: 'Dashboard',
    end: true,
    icon: (
      <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <rect x="3" y="3" width="7" height="7" rx="1.5" stroke="currentColor" strokeWidth="2" />
        <rect x="14" y="3" width="7" height="7" rx="1.5" stroke="currentColor" strokeWidth="2" />
        <rect x="3" y="14" width="7" height="7" rx="1.5" stroke="currentColor" strokeWidth="2" />
        <rect x="14" y="14" width="7" height="7" rx="1.5" stroke="currentColor" strokeWidth="2" />
      </svg>
    ),
  },
  {
    to: '/admin/events',
    label: 'Eventos',
    end: false,
    icon: (
      <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <path
          d="M4 6h16M4 12h16M4 18h10"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
        />
      </svg>
    ),
  },
  {
    to: '/admin/installs',
    label: 'Instalações',
    end: false,
    icon: (
      <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <rect x="6" y="3" width="12" height="18" rx="2" stroke="currentColor" strokeWidth="2" />
        <path d="M11 17.5h2" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
      </svg>
    ),
  },
  {
    to: '/admin/users',
    label: 'Utilizadores',
    end: false,
    icon: (
      <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <circle cx="9" cy="8" r="3.5" stroke="currentColor" strokeWidth="2" />
        <path
          d="M3 19c0-3.3 2.7-5 6-5s6 1.7 6 5"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
        />
        <circle cx="17" cy="9" r="2.5" stroke="currentColor" strokeWidth="2" />
        <path
          d="M17.5 14.3c2 .4 3.5 1.8 3.5 4.2"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
        />
      </svg>
    ),
  },
  {
    to: '/',
    label: 'A minha área',
    end: true,
    icon: (
      <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <circle cx="12" cy="8" r="4" stroke="currentColor" strokeWidth="2" />
        <path
          d="M4 20c0-3.9 3.6-6 8-6s8 2.1 8 6"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
        />
      </svg>
    ),
  },
]

function BrandBadge() {
  return (
    <Link to="/admin" className="inline-flex items-center gap-2.5">
      <span className="inline-flex items-center gap-0.5 rounded-lg border border-border bg-canvas px-2.5 py-1">
        <span className="text-lg font-extrabold tracking-tight text-text">Mo</span>
        <span className="rounded bg-accent px-1 py-0.5 text-lg font-extrabold leading-none tracking-tight text-on-accent">
          Db
        </span>
      </span>
      <span className="rounded-md border border-accent/30 bg-accent/15 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wider text-accent">
        Admin
      </span>
    </Link>
  )
}

export default function AdminLayout() {
  const navigate = useNavigate()
  const { user, logout } = useAuth()

  const handleLogout = async () => {
    await logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="min-h-screen bg-canvas text-text lg:flex">
      {/* Desktop sidebar */}
      <aside className="hidden lg:sticky lg:top-0 lg:flex lg:h-screen lg:w-64 lg:shrink-0 lg:flex-col lg:border-r lg:border-border lg:bg-surface">
        <div className="flex h-16 items-center border-b border-border px-5">
          <BrandBadge />
        </div>

        <nav className="flex-1 space-y-1 p-3" aria-label="Navegação do backoffice">
          {NAV_ITEMS.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) =>
                `flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm font-medium transition-colors ${
                  isActive
                    ? 'bg-accent/15 text-accent border border-accent/25'
                    : 'text-text-muted border border-transparent hover:bg-surface-elevated hover:text-text'
                }`
              }
            >
              {item.icon}
              <span>{item.label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="space-y-3 border-t border-border p-4">
          <div className="rounded-xl border border-border bg-canvas px-3 py-2.5">
            <p className="truncate text-xs font-semibold text-text">
              {user?.displayName || 'Administrador'}
            </p>
            <p className="truncate text-[11px] text-text-muted">{user?.email}</p>
          </div>

          <div className="space-y-1.5">
            <Link
              to="/link"
              className="flex w-full items-center justify-center gap-2 rounded-xl border border-border bg-canvas px-3 py-2 text-xs font-medium text-text transition-colors hover:border-border-strong hover:bg-surface-elevated"
            >
              <svg className="h-4 w-4 text-accent" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                <rect x="3" y="4" width="18" height="13" rx="2" stroke="currentColor" strokeWidth="2" />
                <path
                  d="M8 21h8M12 17v4"
                  stroke="currentColor"
                  strokeWidth="2"
                  strokeLinecap="round"
                />
              </svg>
              <span>Ligar TV</span>
            </Link>
            <button
              type="button"
              onClick={handleLogout}
              className="flex w-full cursor-pointer items-center justify-center gap-2 rounded-xl border border-border px-3 py-2 text-xs font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text"
            >
              <span>Sair</span>
            </button>
          </div>
        </div>
      </aside>

      {/* Mobile top header and navigation */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 border-b border-border bg-surface/95 backdrop-blur lg:hidden">
          <div className="flex items-center justify-between gap-3 px-4 py-3">
            <BrandBadge />
            <div className="flex items-center gap-2">
              <Link
                to="/link"
                className="rounded-lg border border-border bg-canvas px-2.5 py-1.5 text-xs font-medium text-text transition-colors hover:border-border-strong"
              >
                Ligar TV
              </Link>
              <button
                type="button"
                onClick={handleLogout}
                className="cursor-pointer rounded-lg border border-border px-2.5 py-1.5 text-xs font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text"
              >
                Sair
              </button>
            </div>
          </div>

          <nav
            className="flex items-center gap-1 overflow-x-auto border-t border-border px-3 py-2"
            aria-label="Navegação do backoffice"
          >
            {NAV_ITEMS.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  `inline-flex shrink-0 items-center gap-2 rounded-lg px-3 py-1.5 text-xs font-medium transition-colors ${
                    isActive
                      ? 'bg-accent/15 text-accent border border-accent/25'
                      : 'text-text-muted border border-transparent hover:bg-surface-elevated hover:text-text'
                  }`
                }
              >
                {item.icon}
                <span>{item.label}</span>
              </NavLink>
            ))}
          </nav>
        </header>

        <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 sm:px-6 lg:px-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
