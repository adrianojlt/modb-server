import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext.jsx'

function Brand({ to, badge }) {
  return (
    <Link
      to={to}
      aria-label={badge ? `MoDb ${badge}` : 'MoDb'}
      className="inline-flex items-center gap-2.5"
    >
      <span className="inline-flex items-center gap-0.5 rounded-lg border border-border bg-canvas px-2.5 py-1">
        <span className="text-lg font-extrabold tracking-tight text-text">Mo</span>
        <span className="rounded bg-accent px-1 py-0.5 text-lg font-extrabold leading-none tracking-tight text-on-accent">
          Db
        </span>
      </span>
      {badge && (
        <span className="rounded-md border border-accent/30 bg-accent/15 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wider text-accent">
          {badge}
        </span>
      )}
    </Link>
  )
}

/** The colors of a menu item, with the border that the active one shows. */
export function getMenuItemColors(active) {
  return active
    ? 'bg-accent/15 text-accent border border-accent/25'
    : 'text-text-muted border border-transparent hover:bg-surface-elevated hover:text-text'
}

/**
 * Page layout of the backoffice and of the user area: a side menu on desktop, and a header on smaller screens.
 * `navItems` are { to, label, end, icon }, and `brandBadge` is optional. An item can have a `SidebarItem`, a component
 * that takes the place of its link on desktop. The menu is a flex column, so that a part of it can shrink and scroll
 * when it does not fit. When that is not enough, the menu scrolls.
 */
export default function SideMenuLayout({ brandTo, brandBadge, navItems, navLabel }) {
  const navigate = useNavigate()
  const { user, isAdmin, logout } = useAuth()

  const handleLogout = () => {
    // Leaves the page in the same update that clears the session, so that the route guard does not add a returnTo.
    void logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="min-h-screen bg-canvas text-text lg:flex">
      {/* Desktop sidebar */}
      <aside className="hidden lg:sticky lg:top-0 lg:flex lg:h-screen lg:w-64 lg:shrink-0 lg:flex-col lg:border-r lg:border-border lg:bg-surface">
        <div className="flex h-16 shrink-0 items-center border-b border-border px-5">
          <Brand to={brandTo} badge={brandBadge} />
        </div>

        <nav className="flex flex-1 flex-col space-y-1 overflow-y-auto p-3" aria-label={navLabel}>
          {navItems.map((item) =>
            item.SidebarItem ? (
              <item.SidebarItem key={item.to} item={item} />
            ) : (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  `flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm font-medium transition-colors ${getMenuItemColors(isActive)}`
                }
              >
                {item.icon}
                <span>{item.label}</span>
              </NavLink>
            ),
          )}
        </nav>

        <div className="shrink-0 space-y-3 border-t border-border p-4">
          <div className="rounded-xl border border-border bg-canvas px-3 py-2.5">
            <p className="truncate text-xs font-semibold text-text">
              {user?.displayName || (isAdmin ? 'Administrador' : 'Utilizador')}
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
            <Brand to={brandTo} badge={brandBadge} />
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
            aria-label={navLabel}
          >
            {navItems.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  `inline-flex shrink-0 items-center gap-2 rounded-lg px-3 py-1.5 text-xs font-medium transition-colors ${getMenuItemColors(isActive)}`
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
